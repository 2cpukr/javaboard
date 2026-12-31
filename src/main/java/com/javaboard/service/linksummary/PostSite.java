package com.javaboard.service.linksummary;

import java.net.URI;
import java.util.Optional;
import java.util.function.Function;

/**
 * A place for short posts: a link there says only whose post it is, nothing of what it says, and no AI is asked (user
 * decision 2027-01-01). Another place: one more bean of this. Its links are never opened as web pages.
 */
interface PostSite {

    boolean has(String host);

    /**
     * Whose post it is, "X, 홍길동"; empty for a link that is not to a post or does not say.
     *
     * @param json asks an address that answers with JSON; empty when there is no such answer
     */
    Optional<String> author(URI address, Function<URI, Optional<String>> json);
}
