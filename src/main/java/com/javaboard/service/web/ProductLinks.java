package com.javaboard.service.web;

import com.javaboard.dto.board.HoldsLinks;
import com.javaboard.dto.common.CoreAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a shop's short affiliate links in a post or comment into the product's own address, so nobody is paid for them
 * (user decision 2026-12-29): who is paid is hidden behind the short address, so the shop is asked where it leads and only
 * that answer's {@code Location} is read. The server only ever asks the hosts of {@link #SHOPS}, at an address written
 * anew, and takes nothing but an address of the same shop, its marks taken out ({@link CoreAddress}). Nothing about the member is
 * sent. A link the shop does not explain stays as written: the post is never refused for it. At most {@value #MAX_LINKS}
 * links and {@value #MAX_SECONDS} seconds for a form. Uses no database: call it outside a transaction.
 */
@Component
public class ProductLinks {

    static final int MAX_LINKS = 5;
    static final int MAX_SECONDS = 6;
    private static final int MAX_HOPS = 4;
    private static final int TIMEOUT_SECONDS = 3;
    private static final int MAX_AT_ONCE = 8;

    /** The hosts that only lead on, and where a product of the shop is. */
    private record Shop(Pattern leading, Pattern products) {
    }

    private static final List<Shop> SHOPS = List.of(
            shop("link\\.coupang\\.com|coupa\\.ng", "(?:www\\.|m\\.)?coupang\\.com"),
            shop("(?:s\\.click|a)\\.aliexpress\\.com", "(?:[a-z0-9-]+\\.)?aliexpress\\.(?:com|us)"),
            shop("amzn\\.(?:to|eu|asia)|a\\.co", "(?:www\\.)?amazon\\.(?:com|co\\.jp|co\\.uk|de|ca)"));
    private static final Pattern LEADING = Pattern.compile("https?://(?:link\\.coupang\\.com|coupa\\.ng|(?:s\\.click|a)\\.aliexpress\\.com"
            + "|amzn\\.(?:to|eu|asia)|a\\.co)/[A-Za-z0-9/?&=%._~+-]{1,1500}", Pattern.CASE_INSENSITIVE);
    /** What may stand in a text, and in the editor's JSON, as it is. */
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9:/?&=%._~+,;@!$()*#-]{1,1500}");

    private final String site;
    private final Semaphore asking = new Semaphore(MAX_AT_ONCE);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build();

    /** {@code javaboard.links.shop-site}: asked in place of the shops' hosts (in tests only). */
    public ProductLinks(@Value("${javaboard.links.shop-site:}") String site) {
        this.site = site;
    }

    private static Shop shop(String leading, String products) {
        return new Shop(Pattern.compile(leading), Pattern.compile(products));
    }

    /** Replaces the affiliate links in the form's texts; forms without one ask nobody. */
    public void replaceIn(HoldsLinks form) {
        var found = new HashMap<String, String>();
        var giveUp = Instant.now().plusSeconds(MAX_SECONDS);
        form.changeLinks(text -> text == null ? null : LEADING.matcher(text).replaceAll(link -> {
            var product = found.get(link.group());
            if (product == null && found.size() < MAX_LINKS && Instant.now().isBefore(giveUp)) {
                product = product(link.group()).orElse(link.group());
                found.put(link.group(), product);
                if (!product.equals(link.group())) {
                    form.changedLinks().put(link.group(), product);
                }
            }
            return Matcher.quoteReplacement(product == null ? link.group() : product);
        }));
    }

    private Optional<String> product(String link) {
        if (!asking.tryAcquire()) {
            return Optional.empty();
        }
        try {
            var next = URI.create(link);
            var shop = SHOPS.stream().filter(one -> leads(one, URI.create(link))).findFirst().orElseThrow();
            for (int hop = 0; hop < MAX_HOPS; hop++) {
                var leads = ask(next).filter(to -> PLAIN.matcher(to).matches()).map(next::resolve);
                if (leads.isEmpty() || leads.get().getHost() == null) {
                    return Optional.empty();
                }
                next = leads.get();
                if (!leads(shop, next)) {
                    boolean product = shop.products().matcher(host(next)).matches() && next.getPort() == -1 && next.getRawUserInfo() == null
                            && next.getRawPath() != null && next.getRawPath().length() > 1;
                    return product ? Optional.of(CoreAddress.of(next.toString())) : Optional.empty();
                }
            }
            return Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        } finally {
            asking.release();
        }
    }

    private static boolean leads(Shop shop, URI address) {
        return address.getHost() != null && shop.leading().matcher(host(address)).matches();
    }

    private static String host(URI address) {
        return address.getHost().toLowerCase(Locale.ROOT);
    }

    /** Where the shop says this address leads; empty when it does not say. */
    private Optional<String> ask(URI address) {
        var page = address.getRawPath() + (address.getRawQuery() == null ? "" : "?" + address.getRawQuery());
        var at = URI.create((site.isEmpty() ? "https://" + host(address) : site) + page);
        var answer = http.sendAsync(HttpRequest.newBuilder(at).timeout(Duration.ofSeconds(TIMEOUT_SECONDS)).GET().build(),
                HttpResponse.BodyHandlers.discarding());
        try {
            return answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS).headers().firstValue("Location");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException e) {
            return Optional.empty();
        } finally {
            answer.cancel(true);
        }
    }
}
