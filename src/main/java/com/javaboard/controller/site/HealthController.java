package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.service.system.HealthCheck;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /healthz} for an outside uptime watcher (INSTALL 8.6): "ok" when the server and its database answer, 503
 * otherwise. Open to everyone, never blocked by User-Agent nor counted in the statistics, no session; one tiny query.
 */
@Hidden
@RestController
public class HealthController implements SitePublicPages {

    public static final String PATH = "/healthz";

    private final HealthCheck health;

    public HealthController(HealthCheck health) {
        this.health = health;
    }

    @GetMapping(PATH)
    public ResponseEntity<String> health() {
        boolean up = health.databaseUp();
        return ResponseEntity.status(up ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore()).contentType(MediaType.TEXT_PLAIN)
                .body(up ? "ok\n" : "database\n");
    }

    /** The health check answers without signing in. */
    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
