package sdle.shopping_list.network.command;

import sdle.shopping_list.network.ZeroMQManager;
import sdle.shopping_list.network.command.Command;

public class HintedHandoffCommand extends Command {

    private final String surrogateNodeId;
    private final String targetNodeId;
    private final String key;
    private final String value;

    public HintedHandoffCommand(String surrogateNodeId, String targetNodeId, String key, String value) {
        this.surrogateNodeId = surrogateNodeId;
        this.targetNodeId = targetNodeId;
        this.key = key;
        this.value = value;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendHintedHandoff(surrogateNodeId, targetNodeId, key, value);
    }
}
