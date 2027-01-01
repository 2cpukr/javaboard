package com.javaboard.service.linksummary;

import com.javaboard.dto.common.CoreAddress;
import com.javaboard.service.web.PublicAddresses;
import com.javaboard.service.web.WholeAnswer;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.SocketException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Reads the web page behind a link a member posted, to be summarised. The address is a stranger's, so each one, also
 * where a redirect leads (at most {@value #MAX_HOPS}), is checked before it is called ({@link PublicAddresses}): http(s)
 * on its usual port, never this server's own network. Only HTML (or the JSON a site offers for its posts, {@link PostSite}) of at most {@value #MAX_BYTES} bytes, an answer within
 * {@value #TIMEOUT_SECONDS} seconds; nothing about the member is sent. Uses no database: call it outside a transaction.
 * Tests replace this bean.
 */
@Component
public class PageReader {

    /** The site did not answer, or said that it cannot now: the page may well be there later. */
    public static class NoAnswer extends RuntimeException {
        public NoAnswer(String why) {
            super(why, null, false, false);
        }
    }

    /** The site is there but did not give the page: it answered 4xx (bots kept out, a login, no such page) or hung up. */
    public static class Withheld extends RuntimeException {

        /** 0 when it hung up. */
        private final int status;

        public Withheld(int status) {
            super(status == 0 ? "hung up" : "HTTP " + status, null, false, false);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private static final int TOO_MANY_REQUESTS = 429;
    static final int MAX_HOPS = 4;
    static final int TIMEOUT_SECONDS = 8;
    static final int MAX_BYTES = 3 * 1024 * 1024;
    /** How the JDK's {@code BodyHandlers.limiting} says so. */
    private static final String TOO_BIG = "body exceeds capacity";
    private static final int MAX_ADDRESS = 2000;
    private static final String AGENT = "Mozilla/5.0 (compatible; JavaboardLinkSummary/1.0)";
    private static final Pattern CHARSET = Pattern.compile("charset\\s*=\\s*[\"']?([A-Za-z0-9_:.-]{1,40})", Pattern.CASE_INSENSITIVE);

    /** Whether a checked address may be called: its host's addresses are all public. */
    private final Predicate<URI> callable;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build();

    public PageReader() {
        this(PageReader::publicHost);
    }

    PageReader(Predicate<URI> callable) {
        this.callable = callable;
    }

    /** The address without its fragment and marks ({@link CoreAddress}), when it may be read by its look; empty for anything else. */
    public static Optional<URI> checked(String address) {
        if (address == null || address.length() > MAX_ADDRESS) {
            return Optional.empty();
        }
        try {
            var uri = URI.create(URI.create(CoreAddress.of(address.replaceFirst("#.*$", ""))).toASCIIString());
            var scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            boolean usualPort = uri.getPort() == -1 || uri.getPort() == (scheme.equals("https") ? 443 : 80);
            return (scheme.equals("https") || scheme.equals("http")) && usualPort && PublicAddresses.namesHost(uri)
                    ? Optional.of(uri) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static boolean publicHost(URI address) {
        try {
            return checked(address.toString()).isPresent() && PublicAddresses.callable(address.getHost());
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * The page's HTML; empty when it cannot be read (refused address, not HTML, too big).
     *
     * @param refused hosts not to be read, also when a redirect leads there
     * @throws NoAnswer when the site is down, too slow or too busy
     * @throws Withheld when it does not give the page
     */
    public Optional<String> read(URI start, Predicate<String> refused) {
        return read(start, refused, "text/html");
    }

    /** As {@link #read}, for an address that answers with JSON; also empty when the site does not give it. */
    public Optional<String> readJson(URI start, Predicate<String> refused) {
        try {
            return read(start, refused, "application/json");
        } catch (Withheld e) {
            return Optional.empty();
        }
    }

    private Optional<String> read(URI start, Predicate<String> refused, String type) {
        var next = start;
        for (int hop = 0; hop <= MAX_HOPS; hop++) {
            if (refused.test(next.getHost()) || !callable.test(next)) {
                return Optional.empty();
            }
            var answer = ask(next, type);
            if (answer.isEmpty()) {
                return Optional.empty();
            }
            var response = answer.get();
            if (response.statusCode() == 200) {
                return text(response, type);
            }
            if (response.statusCode() >= 500 || response.statusCode() == TOO_MANY_REQUESTS) {
                throw new NoAnswer("HTTP " + response.statusCode());
            }
            if (response.statusCode() / 100 == 4) {
                throw new Withheld(response.statusCode());
            }
            var leads = response.headers().firstValue("Location");
            if (response.statusCode() / 100 != 3 || leads.isEmpty()) {
                return Optional.empty();
            }
            try {
                next = next.resolve(leads.get());
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** The whole answer within the time limit: a page that trickles in is cut off. */
    private Optional<HttpResponse<byte[]>> ask(URI address, String type) {
        var request = HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("User-Agent", AGENT).header("Accept", type).header("Accept-Language", "ko,en;q=0.7").GET().build();
        try {
            return Optional.of(WholeAnswer.of(http, request, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), MAX_BYTES),
                    Duration.ofSeconds(TIMEOUT_SECONDS)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NoAnswer("stopped");
        } catch (HttpTimeoutException | SocketException e) {
            throw new NoAnswer(e.getClass().getSimpleName());
        } catch (IOException e) {
            if (String.valueOf(e.getMessage()).startsWith(TOO_BIG)) {
                return Optional.empty();
            }
            throw new Withheld(0);
        }
    }

    private static Optional<String> text(HttpResponse<byte[]> response, String wanted) {
        var type = response.headers().firstValue("Content-Type").orElse("");
        if (!type.toLowerCase(Locale.ROOT).startsWith(wanted)) {
            return Optional.empty();
        }
        var body = response.body();
        // A page says its charset in the header or near its top; older Korean sites still use EUC-KR.
        var top = new String(body, 0, Math.min(body.length, 4096), StandardCharsets.ISO_8859_1);
        return Optional.of(new String(body, charset(type).or(() -> charset(top)).orElse(StandardCharsets.UTF_8)));
    }

    private static Optional<Charset> charset(String text) {
        var named = CHARSET.matcher(text);
        if (!named.find()) {
            return Optional.empty();
        }
        var name = named.group(1).toLowerCase(Locale.ROOT);
        try {
            // Pages said to be EUC-KR use the letters of its larger form too.
            return Optional.of(Charset.forName(name.equals("euc-kr") || name.startsWith("ks_c_5601") ? "MS949" : name));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
