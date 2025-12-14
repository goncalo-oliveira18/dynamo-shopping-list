# SDLE Assignment

SDLE Assignment of group T02G06.

Group members:

1. Gonçalo Conceição (up202206456@up.pt)  
2. João Mendes (up202208783@up.pt)  
3. José Sousa (up202208817@up.pt)  
4. Pedro Oliveira (up202208345@up.pt)  

## Create nodes 

```
cd src/backend
```

#### Seed Nodes
```
./gradlew run --args="node1 8000"
./gradlew run --args="node2 8001"
./gradlew run --args="node3 8002"
```
#### Other HashRing Nodes
```
./gradlew run --args="node4 8004"
```

## Run Frontend for clients
```
cd src/frontend
```
Install dependencies
```
npm install
```
Start frontend
```
npm run dev
```
Go to your browser at localhost:3000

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


