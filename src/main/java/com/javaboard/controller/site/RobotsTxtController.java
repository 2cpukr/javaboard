package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.service.block.RobotsTxt;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** {@code /robots.txt} as administrators wrote it (/admin/bot-block), open to everyone and never blocked. */
@Hidden
@RestController
public class RobotsTxtController implements SitePublicPages {

    private final RobotsTxt robotsTxt;

    public RobotsTxtController(RobotsTxt robotsTxt) {
        this.robotsTxt = robotsTxt;
    }

    @GetMapping("/robots.txt")
    @Transactional(readOnly = true)
    public ResponseEntity<String> robotsTxt() {
        return ResponseEntity.ok().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(robotsTxt.text() + "\n");
    }

    /** robots.txt is for every visitor and robot. */
    @Override
    public List<String> paths() {
        return List.of("/robots.txt");
    }
}
