# SDLE Second Assignment

## Create nodes (for now)

```
./gradlew run --args="node1 8000 node2:8001,node3:8002"
./gradlew run --args="node2 8001 node1:8000,node3:8002"
./gradlew run --args="node3 8002 node1:8000,node2:8001"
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
SDLE Second Assignment of group T&lt;m&gt;&lt;n&gt;G&lt;p&gt;&lt;q&gt;.

Group members:

1. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
2. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
3. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
4. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
