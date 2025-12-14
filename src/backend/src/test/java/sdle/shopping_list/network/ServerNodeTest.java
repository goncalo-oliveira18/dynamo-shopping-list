package sdle.shopping_list.network;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.CRDT.ShoppingListItem;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.gossip.MembershipEntry;
import sdle.shopping_list.gossip.MembershipState;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.command.Command;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ServerNodeTest {

    @TempDir
    Path tempDir;

    private ServerNode serverNode;
    private DatabaseManager db;
    private MockZeroMQManager mockZmq;
    private HashRingNode selfNode;
    private final int port = 8090;

    @BeforeEach
    void setUp() throws Exception {
        selfNode = new HashRingNode("node1", "localhost", port, 3, 1);
        String dbPath = tempDir.resolve("server_test.db").toString();

        serverNode = new ServerNode(selfNode, dbPath, new ArrayList<>());
        Field dbField = ServerNode.class.getDeclaredField("db");
        dbField.setAccessible(true);
        db = (DatabaseManager) dbField.get(serverNode);
        Field gossipField = ServerNode.class.getDeclaredField("gossipManager");
        gossipField.setAccessible(true);
        GossipManager realGossip = (GossipManager) gossipField.get(serverNode);
        Field ringField = ServerNode.class.getDeclaredField("clusterRing");
        ringField.setAccessible(true);
        HashRing ring = (HashRing) ringField.get(serverNode);

        mockZmq = new MockZeroMQManager(selfNode, db, ring, realGossip);

        Field zmqField = ServerNode.class.getDeclaredField("zmqManager");
        zmqField.setAccessible(true);
        zmqField.set(serverNode, mockZmq);

        realGossip.setZmqManager(mockZmq);

        HashRingNode node2 = new HashRingNode("node2", "localhost", 8091, 3, 1);

        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 1, new ArrayList<>());
        realGossip.addToMembershipTable("node2", entry2);

        Map<String, MembershipEntry> membershipMap = new HashMap<>();
        membershipMap.put(selfNode.getNodeId(), new MembershipEntry(selfNode, MembershipState.UP, 0, ring.generateNodeHashes(selfNode)));
        membershipMap.put(node2.getNodeId(), new MembershipEntry(node2, MembershipState.UP, 0, ring.generateNodeHashes(node2)));

        ring.syncRingWithMembership(membershipMap);

        serverNode.run();
    }

    @AfterEach
    void tearDown() {
        if (serverNode != null) {
            serverNode.shutdown();
        }
    }

    @Test
    void testReadRepairConvergesState() throws Exception {
        String key = "shopping_list_1";

        // Setup Local State (Version A - "Milk")
        ShoppingList localList = new ShoppingList("list1", 100);
        addItemTo(localList, "Milk", 1);
        db.put(key, localList.toJson());

        // Setup Remote State (Version B - "Eggs")
        ShoppingList remoteList = new ShoppingList("list1", 200);
        addItemTo(remoteList, "Eggs", 1);
        mockZmq.setMockResponse("node2", key, remoteList.toJson());

        // Perform HTTP GET
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/get?key=" + key))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        // Assert Immediate Response (R=1 behavior)
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Milk"), "Client should see local data");
        assertFalse(response.body().contains("Eggs"), "Client should NOT see remote data yet (R=1)");

        // Wait for Background Repair
        long deadline = System.currentTimeMillis() + 2000;
        boolean converged = false;
        String finalDbState = "";

        while (System.currentTimeMillis() < deadline) {
            finalDbState = db.get(key);
            if (finalDbState != null && finalDbState.contains("Milk") && finalDbState.contains("Eggs")) {
                converged = true;
                break;
            }
            Thread.sleep(100);
        }

        // Assert Convergence (Local DB)
        assertTrue(converged, "Local DB should eventually contain both Milk and Eggs via Read Repair. Actual: " + finalDbState);

        // Assert Remote Repair (Network)
        boolean sentRepairToNode2 = mockZmq.sentMessages.stream()
                .anyMatch(msg
                        -> msg.targetId.equals("node2")
                && msg.type.equals("PUT_REPLICA")
                && msg.payload.contains("Milk")
                && msg.payload.contains("Eggs")
                );

        assertTrue(sentRepairToNode2, "Server should have sent a PUT_REPLICA repair message to node2");
    }

    /**
     * Helper to add items to a ShoppingList using the CRDT structure.
     */
    private void addItemTo(ShoppingList list, String itemName, int quantity) {
        ShoppingListItem item = new ShoppingListItem(list.getReplicaId(), ShoppingListItem.ItemType.QUANTITY);
        for (int i = 0; i < quantity; i++) {
            item.getTarget().increment();
        }
        list.getShoppingListItems().add(itemName, item);
    }

    static class MockZeroMQManager extends ZeroMQManager {

        private final Map<String, String> mockResponses = new ConcurrentHashMap<>();
        public final List<SentMessage> sentMessages = new CopyOnWriteArrayList<>();

        public MockZeroMQManager(HashRingNode self, DatabaseManager db, HashRing ring, GossipManager gossip) {
            super(self, db, ring, gossip);
        }

        @Override
        public void start() {
            System.out.println("[MOCK] ZMQ Manager started (Simulated)");
        }

        @Override
        public void shutdown() {
            System.out.println("[MOCK] ZMQ Manager shutdown");
        }

        @Override
        public void sendShutdownGossip() {
            // No-op: Don't send gossip during mock test shutdown
        }

        @Override
        public void migrateStoredHandoffs() {
            // No-op: Don't migrate handoffs during mock test shutdown
        }

        @Override
        public void restoreHintedHandoff(String targetNodeId) {
            // No-op
        }

        public void setMockResponse(String nodeId, String key, String jsonValue) {
            mockResponses.put(nodeId + ":" + key, jsonValue);
        }

        @Override
        public void sendForwardGet(String targetNodeId, String key, CompletableFuture<String> future) {
            System.out.println("[MOCK] Intercepted sendForwardGet to " + targetNodeId + " for key " + key);
            new Thread(() -> {
                try {
                    Thread.sleep(50);
                } catch (Exception e) {
                }
                String responseKey = targetNodeId + ":" + key;
                if (mockResponses.containsKey(responseKey)) {
                    future.complete(mockResponses.get(responseKey));
                } else {
                    future.complete("NOT_FOUND");
                }
            }).start();
        }

        @Override
        public CompletableFuture<String> sendPutReplica(String nodeId, String key, String jsonValue) {
            System.out.println("[MOCK] Intercepted sendPutReplica to " + nodeId);
            sentMessages.add(new SentMessage(nodeId, "PUT_REPLICA", jsonValue));
            return CompletableFuture.completedFuture("OK");
        }

        @Override
        public void submitCommand(Command cmd) {
            // Execute immediately on the calling thread for the test
            cmd.execute(this);
        }

        static class SentMessage {

            String targetId;
            String type;
            String payload;

            public SentMessage(String t, String ty, String p) {
                this.targetId = t;
                this.type = ty;
                this.payload = p;
            }
        }
    }
}
