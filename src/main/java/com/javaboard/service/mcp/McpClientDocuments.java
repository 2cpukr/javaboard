package com.javaboard.service.mcp;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Security;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * Reads an AI app's client ID metadata document (CIMD, draft-ietf-oauth-client-id-metadata-document): the JSON at
 * the https address the app uses as its {@code client_id}. The address is checked first: https, a host name (not an IP
 * literal), the default port, a path, no query, fragment or user part; and every address its host resolves to must
 * be on the public internet, so the server is never made to call its own network (SSRF). The connection that follows
 * goes to the addresses just checked: Java keeps a looked-up name for a while (30 seconds by default), so the host
 * cannot answer the check with one address and the connection with another; with that keeping switched off
 * ({@code networkaddress.cache.ttl=0}) no document is read at all. No redirects are followed,
 * the whole read (looking up the host, connecting, the answer to its end) gives up after {@value #TIMEOUT_SECONDS}
 * seconds, the document may be at most {@value #MAX_BYTES} bytes, and only {@value #MAX_AT_ONCE} are read at once.
 * Tests replace this bean.
 */
@Component
public class McpClientDocuments {

    /** A document read: its text and how long it may be kept ({@code Cache-Control: max-age}, when sent). */
    public record Document(String json, Optional<Duration> maxAge) {
    }

    static final int MAX_URL_LENGTH = 255;
    static final int MAX_BYTES = 5 * 1024;
    static final int TIMEOUT_SECONDS = 5;
    static final int MAX_AT_ONCE = 8;
    private static final Pattern MAX_AGE = Pattern.compile("(?:^|[,\\s])max-age=(\\d{1,9})");

    private final Duration timeLimit;
    private final Semaphore reading = new Semaphore(MAX_AT_ONCE);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build();

    public McpClientDocuments() {
        this(Duration.ofSeconds(TIMEOUT_SECONDS));
    }

    McpClientDocuments(Duration timeLimit) {
        this.timeLimit = timeLimit;
    }

    /** Whether the value looks like a CIMD client id (an https address) rather than a registered one. */
    public static boolean isDocumentAddress(String clientId) {
        return clientId != null && clientId.regionMatches(true, 0, "https://", 0, 8);
    }

    /** The address, when it may be a client id document address; empty otherwise. */
    public static Optional<URI> checkedAddress(String value) {
        if (value == null || value.length() > MAX_URL_LENGTH || !value.startsWith("https://")) {
            return Optional.empty();
        }
        try {
            var uri = new URI(value);
            var host = uri.getHost();
            var path = uri.getRawPath();
            if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || uri.getPort() != -1 || path == null || path.length() < 2 || path.contains("/./")
                    || path.contains("/../") || path.endsWith("/.") || path.endsWith("/..")
                    || host.startsWith("[") || host.matches("[0-9.]+") || !host.contains(".")
                    || host.toLowerCase(Locale.ROOT).endsWith(".localhost")) {
                return Optional.empty();
            }
            return Optional.of(uri);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** Whether an address is on the public internet (not this computer, a private network or a special range). */
    static boolean publicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        var bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first != 0 && first < 224 && !(first == 100 && second >= 64 && second < 128) // 100.64/10 shared
                    && !(first == 192 && second == 0 && (bytes[2] & 0xff) == 0) // 192.0.0/24 protocol assignments
                    && !(first == 198 && (second == 18 || second == 19)); // 198.18/15 benchmarking
        }
        return (bytes[0] & 0xfe) != 0xfc; // fc00::/7 unique local
    }

    /** Whether Java keeps looked-up addresses, so the connection uses the ones {@link #read} checked. */
    static boolean keepsCheckedAddresses() {
        return !"0".equals(strip(Security.getProperty("networkaddress.cache.ttl")))
                && !"0".equals(strip(System.getProperty("sun.net.inetaddr.ttl")));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    /**
     * The document at a checked address; empty when it cannot be read (refused address, error, too big, too slow, not
     * 200, too many read at once).
     */
    public Optional<Document> read(URI address) {
        if (!keepsCheckedAddresses()) {
            return Optional.empty();
        }
        return inTime(() -> allPublic(address.getHost()) ? fetch(address) : Optional.empty());
    }

    /**
     * Runs one read on its own thread and waits for it at most the time limit, so the request that asked never waits
     * longer; a read that is late is cut off, and its place is free again once it has ended.
     */
    Optional<Document> inTime(Callable<Optional<Document>> read) {
        if (!reading.tryAcquire()) {
            return Optional.empty();
        }
        var task = new FutureTask<>(read);
        Thread.ofVirtual().name("mcp-client-document").start(() -> {
            try {
                task.run();
            } finally {
                reading.release();
            }
        });
        try {
            return task.get(timeLimit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException e) {
            return Optional.empty();
        } finally {
            task.cancel(true);
        }
    }

    private static boolean allPublic(String host) throws UnknownHostException {
        return Arrays.stream(InetAddress.getAllByName(host)).allMatch(McpClientDocuments::publicAddress);
    }

    Optional<Document> fetch(URI address) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(address).timeout(timeLimit).header("Accept", "application/json").GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.limiting(
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES));
        if (response.statusCode() != 200) {
            return Optional.empty();
        }
        var maxAge = response.headers().firstValue("Cache-Control")
                .map(value -> MAX_AGE.matcher(value.toLowerCase(Locale.ROOT)))
                .filter(java.util.regex.Matcher::find)
                .map(matcher -> Duration.ofSeconds(Long.parseLong(matcher.group(1))));
        return Optional.of(new Document(response.body(), maxAge));
    }
}
