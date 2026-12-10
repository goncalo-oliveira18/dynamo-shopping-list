# Local-First Shopping List

A local-first shopping list application backed by a **Dynamo-style distributed key-value store**, written in Java.
Users can create and edit lists **even when offline**; changes merge automatically and without conflicts thanks to **CRDTs**, and the backend stays **always writable**, even during node failures and network partitions.

Developed for the *Large-Scale Distributed Systems* (SDLE) course at FEUP (grade: 19/20).

---

## Highlights

- **CRDT-based data model**: concurrent edits from multiple devices merge deterministically, with no conflicts to resolve by hand.
- **Consistent-hashing ring** with virtual nodes (tokens) for data partitioning.
- **Replication with tunable quorums**: W=3, R=1, plus background read repair.
- **Gossip-based membership and failure detection**, with no central coordinator.
- **Hinted handoff**, so writes succeed while replicas are down.
- **Reactive rebalancing** when nodes join or leave, with diff-based data migration.
- **Graceful shutdown**: a leaving node redistributes its keys and hints before exiting.
- **Asynchronous, non-blocking messaging** between nodes with ZeroMQ (Router–Dealer).

---

## Demo

[![Demo video](https://img.youtube.com/vi/XVpgHLToBf0/hqdefault.jpg)](https://youtu.be/XVpgHLToBf0)

---

## Architecture

```mermaid
%%{init: {'theme': 'neutral'}}%%
flowchart LR
    subgraph client["Client side"]
        direction TB
        app["React app"]
        idb[("IndexedDB<br/>CRDTs + coordinator cache")]
        app --> idb
    end

    subgraph server["Server side: hash ring, RocksDB on each node"]
        direction TB
        n1((Node)) <-- gossip --> n2((Node))
        n1 <--> n3((Node))
        n2 <--> n4((Node))
        n3 <--> n4
    end

    client -- "GET / PUT" --> server
```

Each server node persists its CRDT and membership state in **RocksDB**. The first request from a client goes to any healthy node; all later requests for that list go straight to its coordinator.

### CRDTs

Each shopping list is a composition of CRDTs, so any two replicas can always be merged:

| CRDT | Role |
|---|---|
| `LWWRegister` | Value paired with a timestamp (last writer wins) |
| `GCounter` | Grow-only counter |
| `PNCounter` | Increment/decrement counter, built from two `GCounter`s |
| `Dot` | Unique event identifier with a monotonically increasing sequence number |
| `AWSet` | Add-Wins set with a causal context |
| `ShoppingListItem` | Two `PNCounter`s (target, acquired) and two `LWWRegister`s (checked, item type) |
| `ShoppingListItemMap` | An `AWSet` of keys mapped to their `ShoppingListItem` states |
| `ShoppingList` | Root object: a `ShoppingListItemMap` and a deletion flag |

### Client synchronisation

- Each client edits its **local copy** of a list, online or offline.
- Periodically, it **GETs** the server state and **PUTs** its own state; merging happens on **both client and server**.
- **Routing:** the first request goes to a known "safe node", which replies with a custom header identifying the key's **coordinator**. Later requests for that key go straight to the coordinator. Clients therefore never need a full view of the ring, and requests skip an extra hop.

### Partitioning

Each node owns *T* random tokens, and the ring is partitioned by token value (Strategy 1 of the Dynamo paper). According to the paper's evaluation, the equal-sized-partition strategy (Strategy 3) gives only a marginally better load distribution, so we chose Strategy 1 for its simpler implementation.

### Replication and consistency (AP system)

The system favours **availability and partition tolerance**: users can always keep shopping.

- **Write quorum W=3:** each key is replicated to its *preference list*, the 3 distinct nodes that follow its hash on the ring. Data survives the simultaneous failure of 2 nodes.
- **Read quorum R=1:** the coordinator answers as soon as the first replica responds, for low latency.
- **Read repair (read-one, repair-all):** after answering, the coordinator checks all replicas in the background and pushes the merged state to any that are stale.

### Membership and failure detection

Nodes exchange periodic `GOSSIP` messages and cooperatively maintain the cluster view. Each node is in one of these states:

| State | Meaning |
|---|---|
| `UP` / `DOWN` | Active / inactive |
| `SUSPECT` | Stopped responding to gossip; triggers hinted handoff |
| `LOADED_FROM_DB` | Tentative state after a restart, so traffic is not routed to stale "ghost" nodes until gossip confirms them |
| `LEAVING` | Graceful shutdown: the node flushes its stored hints to neighbours before exiting |

Only `UP` and `SUSPECT` nodes are placed on the hash ring.

### Hinted handoff

If a replica is `SUSPECT` during a PUT, the write goes to the next available node on the ring. When the suspect node recovers, the node holding the hint forwards the data back to it.

```mermaid
%%{init: {'theme': 'neutral'}}%%
sequenceDiagram
    participant C as Coordinator
    participant A as Replica A (SUSPECT)
    participant B as Next node on the ring
    C-xA: PUT key (no response)
    C->>B: PUT key + hint "belongs to A"
    Note over B: stores the hint
    A-->>B: A is back UP (via gossip)
    B->>A: forwards the stored data
```

### Rebalancing on topology changes

- When a node joins or leaves, nodes **asynchronously scan their local keys** to restore the replication factor.
- **"First survivor" rule:** the first `UP` node in a key's *old* preference list is solely responsible for migrating it, which avoids write storms of several nodes moving the same data.
- **Diff-based transfer:** data is sent only to replicas that are new in the preference list, saving bandwidth.

### Networking and serialisation

- **ZeroMQ Router–Dealer:** one Router accepts incoming messages and one Dealer per peer sends requests. Communication is fully asynchronous and non-blocking.
- **JSON** between clients and servers, for simplicity and wide support.
- **Smile** (binary JSON, via Jackson) between servers, for payloads at least 40% smaller.

---

## Tech stack

**Backend:** Java (Gradle), ZeroMQ, RocksDB, Jackson (JSON / Smile)  
**Frontend:** React, IndexedDB

---

## How to run

### Backend nodes

```shell
cd src/backend
```

Start the seed nodes:

```shell
./gradlew run --args="node1 8000"
./gradlew run --args="node2 8001"
./gradlew run --args="node3 8002"
```

Add more nodes to the ring:

```shell
./gradlew run --args="node4 8004"
```

### Frontend

```shell
cd src/frontend
npm install
npm run dev
```

Then open `http://localhost:3000`.

### Running from the JAR (needed to test graceful shutdown)

`./gradlew run` may not pass the termination signal (Ctrl+C) to the node, so build a standalone JAR:

```shell
./gradlew clean jar
java -jar build/libs/backend-1.0-SNAPSHOT.jar node1 8000
java -jar build/libs/backend-1.0-SNAPSHOT.jar node2 8001
java -jar build/libs/backend-1.0-SNAPSHOT.jar node3 8002
```

To test it, press **Ctrl+C** in a node's terminal. The node catches the signal, redistributes its keys, gossips its `LEAVING` status, and then exits.

---

## Team

Group T02G06, FEUP:

- Gonçalo Conceição
- João Mendes
- José Sousa
- Pedro Gonçalo Oliveira

## References

- DeCandia et al., [*Dynamo: Amazon's Highly Available Key-value Store*](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf), SOSP 2007
- Ink & Switch, [*Local-first software*](https://www.inkandswitch.com/local-first/)
- [ZeroMQ](https://zeromq.org/)
