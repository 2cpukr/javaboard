package com.javaboard.service.linksummary;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Posts on Threads: the account in the address. Its oEmbed tells no name, so nothing is asked. */
@Component
class ThreadsPosts implements PostSite {

    private static final Pattern HOST = Pattern.compile("(?:www\\.)?threads\\.(?:com|net)");
    private static final Pattern POST = Pattern.compile("/(@[A-Za-z0-9_.]{1,30})/post/[A-Za-z0-9_-]{1,40}(?:/.*)?");

    @Override
    public boolean has(String host) {
        return HOST.matcher(host.toLowerCase(Locale.ROOT)).matches();
    }

    @Override
    public Optional<String> author(URI address, Function<URI, Optional<String>> json) {
        var post = POST.matcher(address.getPath() == null ? "" : address.getPath());
        return post.matches() ? Optional.of("스레드, " + post.group(1)) : Optional.empty();
    }
}
