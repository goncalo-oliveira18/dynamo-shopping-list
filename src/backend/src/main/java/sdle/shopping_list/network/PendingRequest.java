package sdle.shopping_list.network;


import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class PendingRequest {
    final String requestId;
    final int requiredAcks;
    final CompletableFuture<String> future;
    final long startTime;
    final List<String> responses;
    int ackCount;
    final String nodeId;
    final String requestType;

    PendingRequest(String requestId, int requiredAcks, CompletableFuture<String> future, String nodeId, String requestType) {
        this.requestId = requestId;
        this.requiredAcks = requiredAcks;
        this.future = future;
        this.startTime = System.currentTimeMillis();
        this.responses = new ArrayList<>();
        this.ackCount = 0;
        this.nodeId = nodeId;
        this.requestType = requestType;
    }

    synchronized void addAck() {
        ackCount++;
        if (ackCount >= requiredAcks && !future.isDone()) {
            future.complete("OK");
        }
    }

    synchronized void addResponse(String response) {
        responses.add(response);
        if (responses.size() >= requiredAcks && !future.isDone()) {
            future.complete(String.join(",", responses));
        }
    }
}