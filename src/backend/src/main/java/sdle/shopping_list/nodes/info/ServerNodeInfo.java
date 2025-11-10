package sdle.shopping_list.nodes.info;

public class ServerNodeInfo {
    private String address;
    private int port;
    private String nodeId;

    public ServerNodeInfo(String nodeId, String address, int port) {
        this.nodeId = nodeId;
        this.address = address;
        this.port = port;
    }

    public String getAddress() {
        return address;
    }

    public int getPort() {
        return port;
    }

    public String getNodeId() {
        return nodeId;
    }
}
