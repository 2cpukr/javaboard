package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Lets the browser fetch a post before it is clicked, so it opens at once (site setting {@value #KEY}, on by default):
 * every site page names a rules file in its {@code Speculation-Rules} header ({@link PrefetchAdvice}), which says to
 * prefetch links to posts ({@code /boards/<code>/<id>}) when the pointer rests on them or presses them (moderate: 200
 * ms), on phones only when they are touched (conservative; a phone's "moderate" fetches whatever is on the screen).
 * Chrome and Edge do this, other browsers ignore the header. What a prefetched post must not do is in
 * {@link PrefetchRequest}. The page's Content-Security-Policy allows no inline rules, hence the file.
 */
@Hidden
@RestController
public class PrefetchRules implements SitePublicPages, SiteSettingDefinitions {

    public static final String KEY = "site.prefetch_posts";
    static final String WIDE = "/prefetch-rules/pointer.json";
    static final String PHONE = "/prefetch-rules/touch.json";
    private static final SiteSettingDefinition SETTING = SiteSettingDefinition.bool(KEY, true,
            "글 미리 받기: 글 링크에 마우스를 올리면(휴대폰은 누르는 순간) 브라우저가 글을 미리 받아 바로 열림. 크롬·엣지만 해당하고, 누르지 않은 글도 받으므로 서버 요청이 조금 늘어남");

    private static final MediaType TYPE = MediaType.parseMediaType("application/speculationrules+json");
    /** One path segment after the board: posts, and the board's own pages, of which the write form is left out. */
    private static final String RULES = """
            {"prefetch":[{"where":{"and":[{"href_matches":"%1$s/boards/:code/:post"},\
            {"not":{"href_matches":"%1$s/boards/:code/write"}},\
            {"not":{"selector_matches":"[data-no-prefetch]"}}]},"eagerness":"%2$s"}]}""";

    private final CachedSetting<Boolean> enabled;

    public PrefetchRules(SettingCache settings) {
        this.enabled = settings.flag(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING);
    }

    /** The value of the {@code Speculation-Rules} header for this visitor's pages; empty while it is off. */
    Optional<String> header(HttpServletRequest request) {
        if (!enabled.get()) {
            return Optional.empty();
        }
        return Optional.of('"' + request.getContextPath() + (PhoneRequest.phone(request) ? PHONE : WIDE) + '"');
    }

    @GetMapping(WIDE)
    public ResponseEntity<String> wide(HttpServletRequest request) {
        return rules(request, "moderate");
    }

    @GetMapping(PHONE)
    public ResponseEntity<String> phone(HttpServletRequest request) {
        return rules(request, "conservative");
    }

    private static ResponseEntity<String> rules(HttpServletRequest request, String eagerness) {
        return ResponseEntity.ok().contentType(TYPE)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .body(RULES.formatted(request.getContextPath(), eagerness));
    }

    @Override
    public List<String> paths() {
        return List.of(WIDE, PHONE);
    }
}
