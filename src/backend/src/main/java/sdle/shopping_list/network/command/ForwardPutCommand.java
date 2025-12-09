package sdle.shopping_list.network.command;

import sdle.shopping_list.network.ZeroMQManager;
import sdle.shopping_list.network.command.Command;

public class ForwardPutCommand extends Command {

    private final String targetNodeId;
    private final String key;
    private final String value;

    public ForwardPutCommand(String targetNodeId, String key, String value) {
        this.targetNodeId = targetNodeId;
        this.key = key;
        this.value = value;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendForwardPut(targetNodeId, key, value, future);
    }
}