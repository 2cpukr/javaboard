package com.javaboard.service.linksummary;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Posts on X: the author's name from X's public oEmbed (no key, no script of X's), else the account in the address, as of a
 * post that is protected.
 */
@Component
class XPosts implements PostSite {

    private static final Pattern HOST = Pattern.compile("(?:(?:www|mobile|m)\\.)?(?:x|twitter)\\.com");
    private static final Pattern POST = Pattern.compile("/([A-Za-z0-9_]{1,15})(?:/web)?/status(?:es)?/(\\d{1,20})(?:/.*)?");
    /** Stands for no account: x.com/i/status/20. */
    private static final String NOBODY = "i";

    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public boolean has(String host) {
        return HOST.matcher(host.toLowerCase(Locale.ROOT)).matches();
    }

    @Override
    public Optional<String> author(URI address, Function<URI, Optional<String>> ask) {
        var post = POST.matcher(address.getPath() == null ? "" : address.getPath());
        if (!post.matches()) {
            return Optional.empty();
        }
        var account = post.group(1);
        return ask.apply(URI.create("https://publish.x.com/oembed?omit_script=1&dnt=1&url="
                        + URLEncoder.encode("https://x.com/" + account + "/status/" + post.group(2), StandardCharsets.UTF_8)))
                .flatMap(this::name).or(() -> account.equals(NOBODY) ? Optional.empty() : Optional.of("@" + account))
                .map(name -> "X, " + name);
    }

    private Optional<String> name(String answer) {
        try {
            return Optional.of(json.readTree(answer).path("author_name").asString("").strip()).filter(name -> !name.isEmpty());
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }
}
