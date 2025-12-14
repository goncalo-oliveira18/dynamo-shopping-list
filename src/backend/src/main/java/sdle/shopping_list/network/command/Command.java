package sdle.shopping_list.network.command;

import java.util.concurrent.CompletableFuture;

import sdle.shopping_list.network.ZeroMQManager;

// Basically a command that performs a zmqManager action
public abstract class Command {

    protected CompletableFuture<String> future;

    public Command() {
        this.future = new CompletableFuture<>();
    }

    public Command(CompletableFuture<String> future) {
        this.future = future;
    }

    public CompletableFuture<String> getFuture() {
        return future;
    }

    public abstract void execute(ZeroMQManager zmqManager);
}
