package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.block.RobotsTxt;
import com.javaboard.service.board.sitemap.Sitemap;
import com.javaboard.service.mail.SiteAddress;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * {@code /robots.txt} as administrators wrote it (/admin/bot-block), open to everyone and never blocked.
 * The address of the sitemap is added at the end unless they wrote one themselves ({@link RobotsTxt#withSitemap}).
 */
@Hidden
@RestController
public class RobotsTxtController implements SitePublicPages {

    private final RobotsTxt robotsTxt;
    private final SiteAddress address;

    public RobotsTxtController(RobotsTxt robotsTxt, SiteAddress address) {
        this.robotsTxt = robotsTxt;
        this.address = address;
    }

    @GetMapping("/robots.txt")
    @Transactional(readOnly = true)
    public ResponseEntity<String> robotsTxt() {
        return ResponseEntity.ok().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(robotsTxt.withSitemap(address.current() + Sitemap.INDEX) + "\n");
    }

    /** robots.txt is for every visitor and robot. */
    @Override
    public List<String> paths() {
        return List.of("/robots.txt");
    }
}
