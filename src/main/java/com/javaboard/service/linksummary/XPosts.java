package com.javaboard.service.linksummary;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Posts on X (user decision 2026-12-31), from its public oEmbed: no key, no script of X's, and nothing for a post that is
 * deleted or protected. Shown as "X, 글쓴이 이름" with a short summary only.
 */
@Component
class XPosts implements PostSite {

    private static final Pattern HOST = Pattern.compile("(?:(?:www|mobile|m)\\.)?(?:x|twitter)\\.com");
    private static final Pattern POST = Pattern.compile("/([A-Za-z0-9_]{1,15})(?:/web)?/status(?:es)?/(\\d{1,20})(?:/.*)?");
    /** The addresses X puts for links and pictures: they say nothing. */
    private static final Pattern SHORT_ADDRESS = Pattern.compile("(?:https?://t\\.co|pic\\.(?:twitter|x)\\.com)/\\S+");
    /** With less than this there is a picture or a greeting, nothing to summarise. */
    private static final int MIN_TEXT = 10;

    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public boolean has(String host) {
        return HOST.matcher(host.toLowerCase(Locale.ROOT)).matches();
    }

    @Override
    public Optional<URI> question(URI address) {
        var post = POST.matcher(address.getPath() == null ? "" : address.getPath());
        return post.matches() ? Optional.of(URI.create("https://publish.x.com/oembed?omit_script=1&dnt=1&url="
                + URLEncoder.encode("https://x.com/" + post.group(1) + "/status/" + post.group(2), StandardCharsets.UTF_8))) : Optional.empty();
    }

    @Override
    public Optional<LinkPage> page(String answer) {
        try {
            var post = json.readTree(answer);
            var said = PageText.firstParagraph(post.path("html").asString(""));
            var text = SHORT_ADDRESS.matcher(said).replaceAll("").strip();
            var author = post.path("author_name").asString("").strip();
            return text.length() < MIN_TEXT ? Optional.empty()
                    : Optional.of(new LinkPage(new PageText("(제목 없음, X에 올린 짧은 글)", text), Optional.empty(), author.isEmpty() ? "X" : "X, " + author));
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }
}
