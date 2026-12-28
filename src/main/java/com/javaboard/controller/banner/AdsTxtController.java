package com.javaboard.controller.banner;

import com.javaboard.controller.site.PlainTextFile;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.banner.AdsTxt;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * {@code /ads.txt} and, for the app's ads, {@code /app-ads.txt} as administrators wrote them ({@link AdsTxt}), open to
 * everyone and never blocked. Without a text it is 404, which advertising systems read as "no such file"; an empty
 * file would mean that nobody may sell ads here.
 */
@Hidden
@RestController
public class AdsTxtController implements SitePublicPages {

    public static final String PATH = "/ads.txt";
    public static final String APP_PATH = "/app-ads.txt";

    private final AdsTxt adsTxt;

    public AdsTxtController(AdsTxt adsTxt) {
        this.adsTxt = adsTxt;
    }

    @GetMapping(PATH)
    public ResponseEntity<String> adsTxt() {
        return PlainTextFile.ifWritten(adsTxt.site());
    }

    @GetMapping(APP_PATH)
    public ResponseEntity<String> appAdsTxt() {
        return PlainTextFile.ifWritten(adsTxt.app());
    }

    @Override
    public List<String> paths() {
        return List.of(PATH, APP_PATH);
    }
}
