package sdle.shopping_list.network;

import java.util.concurrent.CompletableFuture;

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
