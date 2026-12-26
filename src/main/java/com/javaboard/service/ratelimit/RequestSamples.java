package com.javaboard.service.ratelimit;

import java.util.ArrayList;
import java.util.List;

/** What a throttled client's requests say they were sent by and what they asked for, added to as they are refused. */
final class RequestSamples {

    /** Different senders told apart at one address; more change nothing on the screen. */
    private static final int MAX_AGENTS = 5;
    private static final int MAX_PATHS = 10;

    /** As the record keeps them. */
    record Stored(RequestAgent agent, String userAgents, String paths) {
    }

    private final List<RequestAgent> agents = new ArrayList<>();
    private final RequestTally userAgents = new RequestTally(MAX_AGENTS);
    private final RequestTally paths = new RequestTally(MAX_PATHS);

    RequestSamples(RequestSender first) {
        add(first);
    }

    synchronized void add(RequestSender request) {
        paths.add(request.path());
        // One without a User-Agent is a sender too, only without a text to keep.
        boolean seen = !request.userAgent().isEmpty() && !userAgents.add(request.userAgent());
        if (seen || agents.size() >= MAX_AGENTS) {
            return;
        }
        var agent = RequestAgent.of(request.userAgent());
        if (!agents.contains(agent)) {
            agents.add(agent);
        }
    }

    synchronized Stored stored() {
        return new Stored(RequestAgent.together(agents), userAgents.text(), paths.text());
    }
}
