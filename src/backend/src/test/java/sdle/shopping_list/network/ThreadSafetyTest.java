package sdle.shopping_list.network;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.command.Command;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit 5 Test Suite for Concurrency and Thread Safety in ZeroMQManager.
 */
class ThreadSafetyTest {

    @TempDir
    Path tempDir;

    private ZeroMQManager zmqManager;
    private DatabaseManager mockDb;
    private GossipManager dummyGossip;

    @BeforeEach
    void setUp() {
        String dbPath = tempDir.resolve("test_conc.db").toString();
        
        int randomPort = 9000 + (int)(Math.random() * 1000); 
        HashRingNode mockSelf = new HashRingNode("node1", "127.0.0.1", randomPort, 3, 1);
        
        mockDb = new DatabaseManager(dbPath);
        HashRing mockRing = new HashRing();

        dummyGossip = new GossipManager(mockSelf, mockDb, mockRing, new ConcurrentHashMap<>());
        
        zmqManager = new ZeroMQManager(mockSelf, mockDb, mockRing, dummyGossip);
        zmqManager.start();
    }

    @AfterEach
    void tearDown() {
        if (zmqManager != null) {
            zmqManager.shutdown();
        }
        if (dummyGossip != null) {
            dummyGossip.shutdown();
        }
        if (mockDb != null) {
            mockDb.close();
        }
    }

    /**
     * TEST 1: Reactor Thread Isolation
     * Verifies that logic submitted via submitCommand runs strictly on the "ZMQ-Reactor" thread.
     */
    @Test
    void testCommandExecutionOnReactorThread() {
        CompletableFuture<String> threadNameFuture = new CompletableFuture<>();

        // Submit a command that captures the name of the thread running it
        zmqManager.submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager manager) {
                threadNameFuture.complete(Thread.currentThread().getName());
            }
        });

        // Assert within a timeout
        assertDoesNotThrow(() -> {
            String threadName = threadNameFuture.get(2, TimeUnit.SECONDS);
            assertEquals("ZMQ-Reactor", threadName, "Command MUST execute on the Reactor thread");
        });
    }

    /**
     * TEST 2: High Concurrency Load Test
     * Simulates 50 threads blasting the manager. Verifies the queue doesn't crash/deadlock.
     */
    @Test
    void testConcurrentCommandSubmission() throws InterruptedException {
        int threadCount = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Callable<Boolean>> tasks = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            int id = i;
            tasks.add(() -> {
                try {
                    ShoppingList list = new ShoppingList("list_" + id, 123);
                    String json = list.toJson();
                    // This method internally calls submitCommand -> sendMessageInternal
                    // We expect this to queue successfully without throwing exceptions
                    // It will eventually fail or timeout because no peers exist, but it shouldn't CRASH.
                    zmqManager.sendPutReplica("node_x", "key_" + id, json);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            });
        }

        // Execute all threads
        List<Future<Boolean>> results = executor.invokeAll(tasks);
        executor.shutdown();
        boolean terminated = executor.awaitTermination(5, TimeUnit.SECONDS);
        
        assertTrue(terminated, "Executor did not terminate in time");

        // Verify the Reactor thread is still alive and processing commands
        CompletableFuture<Boolean> reactorCheck = new CompletableFuture<>();
        zmqManager.submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager manager) {
                reactorCheck.complete(true);
            }
        });

        assertDoesNotThrow(() -> {
            boolean alive = reactorCheck.get(2, TimeUnit.SECONDS);
            assertTrue(alive, "Reactor thread should still process commands after load spike");
        });
    }
}