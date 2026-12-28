package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.board.sitemap.Sitemap;
import com.javaboard.service.mail.SiteAddress;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * {@code /sitemap.xml} and the files it lists ({@link Sitemap}), with the addresses the pages themselves name as
 * canonical. robots.txt tells search engines where it is ({@link RobotsTxtController}).
 */
@Hidden
@RestController
public class SitemapController implements SitePublicPages {

    private static final MediaType XML = new MediaType(MediaType.APPLICATION_XML, StandardCharsets.UTF_8);

    /**
     * A browser shows XML with styles and a small picture of its own, which the site's policy would refuse. A sitemap is only escaped
     * addresses, so here those are allowed and everything else is not.
     */
    private static final String POLICY = "default-src 'none'; style-src 'unsafe-inline'; img-src data:; frame-ancestors 'none'";

    private final Sitemap sitemap;
    private final SiteAddress address;

    public SitemapController(Sitemap sitemap, SiteAddress address) {
        this.sitemap = sitemap;
        this.address = address;
    }

    @GetMapping(Sitemap.INDEX)
    public ResponseEntity<String> index() {
        return xml(sitemap.index(address.current()));
    }

    @GetMapping(Sitemap.BOARDS)
    public ResponseEntity<String> boards() {
        return xml(sitemap.boards(address.current()));
    }

    @GetMapping(Sitemap.POSTS + "{file:\\d{1,9}}.xml")
    public ResponseEntity<String> posts(@PathVariable long file) {
        return sitemap.posts(address.current(), file).map(SitemapController::xml)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static ResponseEntity<String> xml(String body) {
        return ResponseEntity.ok().header("Content-Security-Policy", POLICY).contentType(XML).body(body);
    }

    /** Search engines read it without signing in. */
    @Override
    public List<String> paths() {
        return List.of(Sitemap.INDEX, Sitemap.BOARDS, Sitemap.POSTS + "*.xml");
    }
}
