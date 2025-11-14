# SDLE Second Assignment

## Create nodes (for now)
#### Seed Nodes
```
./gradlew run --args="node1 8000"
./gradlew run --args="node2 8001"
./gradlew run --args="node3 8002"
```
#### Nodes
```
./gradlew run --args="node4 8004"
```

Right now you are passing the state explicitly

## Update example

```
curl -X PUT "http://127.0.0.1:8000/put?key=apple" -d '{"price": 1.99, "stock": 100}' -H "Content-Type: application/json"
```

## Get example

```
curl "http://127.0.0.1:8000/get?key=apple"
```

## Node startup and gossip behavior

When starting up fresh, the node loads the database entries as **suspect** and merges them with the **seed nodes marked as up**, inserting all of them into the HashRing. This gives the node an initial view of the cluster while treating previously known nodes as potentially down until gossip confirms they are alive.

The node starts gossiping periodically. During gossip merges, it updates the HashRing with the merged membership information and writes the updated state to the database. If a gossiped node is marked as suspect (regardless of whether the gossip originated from itself or another peer), it is promoted to **up** to reflect that it is responsive. This ensures the cluster gradually converges to a consistent view of active nodes.

When receiving a client request, the node only routes to **up nodes**, skipping any nodes still marked as suspect. This prevents failed requests or lost updates due to unavailable nodes.

During graceful shutdown, the node identifies which peers will take over its key ranges, replicates or transfers the relevant data to them, and removes itself from the in-memory HashRing. Optionally, it cleans up the local database to remove stale membership entries, so that upon the next startup it does not rely on outdated information. Gossip about leaving or shutdown status is sent to the peers that will receive the keys.

---

SDLE Second Assignment of group T<m><n>G<p><q>.

Group members:

1. <first name> <family name> (<email address>)
2. <first name> <family name> (<email address>)
3. <first name> <family name> (<email address>)
4. <first name> <family name> (<email address>)
