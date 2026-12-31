package com.javaboard.service.web;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * An HTTP answer that is there as a whole within a time limit. The limit of {@link HttpRequest.Builder#timeout} ends
 * with the headers, so a body that trickles in or stops half way would be waited for without end; here it is cut off
 * and the connection closed.
 */
public final class WholeAnswer {

    private WholeAnswer() {
    }

    /** @throws IOException also when the limit passed ({@link HttpTimeoutException}) */
    public static <T> HttpResponse<T> of(HttpClient http, HttpRequest request, HttpResponse.BodyHandler<T> body, Duration limit)
            throws IOException, InterruptedException {
        var answer = http.sendAsync(request, body);
        try {
            return answer.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new HttpTimeoutException("no whole answer in time");
        } catch (ExecutionException e) {
            throw e.getCause() instanceof IOException failure ? failure : new IOException(e.getCause());
        } finally {
            answer.cancel(true);
        }
    }
}
