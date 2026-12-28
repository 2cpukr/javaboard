package com.javaboard.controller.banner;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.banner.AdsTxt;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * {@code /ads.txt} as administrators wrote it ({@link AdsTxt}), open to everyone and never blocked. Without a text it
 * is 404, which advertising systems read as "no ads.txt"; an empty file would mean that nobody may sell ads here.
 */
@Hidden
@RestController
public class AdsTxtController implements SitePublicPages {

    public static final String PATH = "/ads.txt";

    private final AdsTxt adsTxt;

    public AdsTxtController(AdsTxt adsTxt) {
        this.adsTxt = adsTxt;
    }

    @GetMapping(PATH)
    public ResponseEntity<String> adsTxt() {
        var text = adsTxt.text();
        if (text.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(text + "\n");
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
