package com.javaboard.service.linksummary;

import java.net.URI;
import java.util.Optional;

/**
 * A site whose pages are written by scripts, so a post there is asked for at the address the site offers for showing its
 * posts elsewhere (oEmbed). Another site: one more bean of this. Its links are never opened as web pages.
 */
interface PostSite {

    boolean has(String host);

    /** Where to ask for the post; empty for a link that is not to a post. */
    Optional<URI> question(URI address);

    /** The post in the site's answer; empty when it has no words to summarise. */
    Optional<LinkPage> page(String json);
}
