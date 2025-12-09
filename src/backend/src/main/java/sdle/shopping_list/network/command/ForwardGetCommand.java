package sdle.shopping_list.network.command;

import sdle.shopping_list.network.ZeroMQManager;
import sdle.shopping_list.network.command.Command;

public class ForwardGetCommand extends Command {

    private final String targetNodeId;
    private final String key;

    public ForwardGetCommand(String targetNodeId, String key) {
        this.targetNodeId = targetNodeId;
        this.key = key;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendForwardGet(targetNodeId, key, future);
    }
}