package com.javaboard.controller.site;

import com.javaboard.config.custom.AdminThemeVariables;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Duration;

/**
 * The colour variables of a site's own themes as a stylesheet for the admin pages ({@link AdminThemeVariables}):
 * the same values anyone can already read in the site's custom.css, so it is open like the other site files (the
 * admin sign-in page loads it before anyone is signed in). Its address carries a version, so browsers may keep it.
 */
@Controller
public class AdminThemeController {

    private final AdminThemeVariables variables;

    public AdminThemeController(AdminThemeVariables variables) {
        this.variables = variables;
    }

    @GetMapping(AdminThemeVariables.PATH)
    public ResponseEntity<String> stylesheet() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/css;charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .body(variables.css());
    }
}
