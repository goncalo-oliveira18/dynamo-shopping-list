# SDLE Second Assignment

## Create hashring nodes (for now) 

```
./gradlew run --args="server node1 5001 node1:5001,node2:5002,node3:5003"
./gradlew run --args="server node2 5002 node1:5001,node2:5002,node3:5003"
./gradlew run --args="server node3 5003 node1:5001,node2:5002,node3:5003"
```
## Create proxy (for now will have more in future) 

```
./gradlew run --args="proxy proxy1 6000 node1:5001,node2:5002,node3:5003"
```
## Example
```
curl -X PUT "http://127.0.0.1:6000/put?key=test" -d '{"value":"world"}' -H "Content-Type: application/json"
curl "http://127.0.0.1:6000/get?key=test"
```
SDLE Second Assignment of group T&lt;m&gt;&lt;n&gt;G&lt;p&gt;&lt;q&gt;.

Group members:

1. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
2. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
3. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
4. &lt;first name&gt; &lt;family name&gt; (&lt;email address&gt;)
