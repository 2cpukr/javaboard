package com.javaboard.support;

import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stands in for Firebase Cloud Messaging (HTTP v1) and keeps the messages it was sent. Tokens in {@link #gone} answer
 * 404 UNREGISTERED.
 */
public final class FakeFcmServer extends FakeServiceAccount {

    public final List<JsonNode> messages = new CopyOnWriteArrayList<>();
    public final Set<String> gone = ConcurrentHashMap.newKeySet();

    public FakeFcmServer() {
        super("push", "https://www.googleapis.com/auth/firebase.messaging");
        answer("/v1/projects/" + PROJECT + "/messages:send", exchange -> {
            var message = json.readTree(exchange.getRequestBody().readAllBytes()).path("message");
            if (gone.contains(message.path("token").asString())) {
                send(exchange, 404, "{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}");
                return;
            }
            messages.add(message);
            send(exchange, 200, "{\"name\":\"projects/" + PROJECT + "/messages/1\"}");
        });
    }
}
