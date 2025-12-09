package sdle.shopping_list.network.command;

import sdle.shopping_list.network.ZeroMQManager;

import java.util.concurrent.CompletableFuture;

// Basically a command that performs a zmqManager action
public abstract class Command {
    protected final CompletableFuture<String> future;
    
    public Command() {
        this.future = new CompletableFuture<>();
    }
    
    public CompletableFuture<String> getFuture() {
        return future;
    }
    
    public abstract void execute(ZeroMQManager zmqManager);
}
