package com.javaboard.controller.site;

import com.javaboard.controller.support.PublicImageResponses;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The site icon the administrator uploaded, open to everyone (every page's tab icon). */
@Hidden
@RestController
public class SiteIconController {

    private final SiteIconStore icons;

    public SiteIconController(SiteIconStore icons) {
        this.icons = icons;
    }

    @GetMapping(SiteIconStore.URL_PREFIX + "{name}")
    public ResponseEntity<Resource> icon(@PathVariable String name) {
        return PublicImageResponses.of(icons, name);
    }
}
