# SDLE Second Assignment

## Create nodes (for now)
#### Seed Nodes
```
./gradlew run --args="node1 8000"
./gradlew run --args="node2 8001"
./gradlew run --args="node3 8002"
./gradlew run --args="node4 8003"
./gradlew run --args="node5 8004"
./gradlew run --args="node6 8005"
```
#### Nodes
```
./gradlew run --args="node4 8004"
```

## Example
```
curl -X PUT "http://127.0.0.1:8000/put?key=apple" -d '{"price": 1.99, "stock": 100}' -H "Content-Type: application/json"
curl "http://127.0.0.1:8000/get?key=apple"
```

## Node startup and gossip behavior

When starting up fresh, the node loads any membership entries from the database as **suspect** and merges them with the **seed nodes marked as up**, inserting all of them into the HashRing. This provides an initial view of the cluster while treating previously known nodes as potentially inactive until gossip confirms otherwise.

The node then begins periodic gossiping. During gossip merges, it updates the HashRing with the merged membership information and writes the updated state back to the database. If a node marked as suspect successfully participates in gossip, regardless of whether it initiated or responded to the gossip, it is immediately promoted to **up**, since it is demonstrably alive. Over time, this allows all nodes to converge on a consistent cluster membership.

The node applies **failure-based state transitions** to detect unreachable nodes:

* If an **up** node fails to respond to gossip attempts several times in a row, it is moved to **suspect**.
* A **suspect** node that continues failing further gossip attempts is eventually marked **down**, meaning it is considered inactive and removed from the HashRing.
* A **suspect** node that later responds to gossip is immediately promoted back to **up**.

This mechanism ensures that membership gradually stabilizes even in the presence of temporary network issues or node restarts.

When receiving a client request, the node only routes to **up nodes**, skipping any nodes still marked as suspect or down. This prevents misrouting and failed operations due to unreachable peers.

During graceful shutdown, the node identifies which peers will take over its key ranges, transfers or replicates the relevant data to them and removes itself from the in-memory HashRing. The node also gossips its leaving status to the peers receiving the keys, allowing them to update their membership view accordingly.

---

## Build and Run with Fat Jar

**Note:** Use this method to test **Graceful Shutdown**. Running via `./gradlew run` may not propagate the termination signal (Ctrl+C) correctly, preventing the node from executing its leaving logic.

### 1. Compile and Build
First, clean and build the project to generate the standalone jar file:
```bash
./gradlew clean jar
```

### 2. Run Nodes

Once built, you can run the nodes using the generated jar located in `build/libs/`.

```bash
java -jar build/libs/backend-1.0-SNAPSHOT.jar node1 8000
java -jar build/libs/backend-1.0-SNAPSHOT.jar node2 8001
java -jar build/libs/backend-1.0-SNAPSHOT.jar node3 8002
```
#### To Test Graceful Shutdown

1.  Start a node (e.g., node1) using the command above.
2.  Press **Ctrl+C** in its terminal.
3.  The node should catch the signal, redistribute its keys, gossip its "leaving" status, and then exit.


SDLE Second Assignment of group T<m><n>G<p><q>.

Group members:

1. <first name> <family name> (<email address>)
2. <first name> <family name> (<email address>)
3. <first name> <family name> (<email address>)
4. <first name> <family name> (<email address>)
