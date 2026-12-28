package com.javaboard.service.settings;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The codes by which search engines see that the site is its administrators' (Naver Search Advisor, Google Search
 * Console), put in the first page's head as the tag they ask for. Administrators may paste that whole tag; only the
 * code in it is kept, and the page writes the tag itself.
 */
@Component
public class SiteOwnership implements SiteSettingDefinitions {

    /** A search engine: its setting and the name of its tag. */
    enum Engine {
        NAVER("seo.naver_verification", "naver-site-verification", "네이버 서치어드바이저"),
        GOOGLE("seo.google_verification", "google-site-verification", "구글 서치 콘솔");

        final String key;
        final String tag;
        final String label;
        private final Pattern pasted;

        Engine(String key, String tag, String label) {
            this.key = key;
            this.tag = tag;
            this.label = label;
            this.pasted = Pattern.compile("<meta\\b(?=[^>]*\\bname\\s*=\\s*[\"']" + tag + "[\"'])[^>]*\\bcontent\\s*=\\s*[\"']([^\"'>]*)[\"']",
                    Pattern.CASE_INSENSITIVE);
        }

        /** The code in a pasted tag, or the code by itself ({@code ""} for an empty value); empty when there is none. */
        Optional<String> code(String value) {
            var text = value == null ? "" : value.strip();
            if (text.isEmpty()) {
                return Optional.of("");
            }
            var tagged = pasted.matcher(text);
            // Google's code for a DNS record is written as name=code.
            var code = tagged.find() ? tagged.group(1).strip() : text.startsWith(tag + "=") ? text.substring(tag.length() + 1) : text;
            return Optional.of(code).filter(found -> CODE.matcher(found).matches());
        }

        private SiteSettingDefinition definition() {
            return new SiteSettingDefinition(key, "STRING", "",
                    label + " 소유 확인: HTML 태그 방법으로 받은 태그를 그대로 붙이거나 content의 코드만 입력(코드만 저장, 첫 화면에만 들어감, 비우면 넣지 않음). 확인된 뒤에도 지우지 않음",
                    this::code, label + "의 확인 코드를 찾을 수 없습니다. <meta name=\"" + tag + "\" ...> 태그를 그대로 붙이거나 코드만 입력하세요.");
        }
    }

    /** A tag of the first page's head. */
    public record Mark(String name, String content) {
    }

    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{16,100}");

    private final Map<Engine, CachedSetting<String>> codes = new EnumMap<>(Engine.class);

    public SiteOwnership(SettingCache cache) {
        for (var engine : Engine.values()) {
            codes.put(engine, cache.of(engine.key, engine::code, ""));
        }
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(Engine.NAVER.definition(), Engine.GOOGLE.definition());
    }

    /** The tags to show, one for each engine that has a code. */
    @Transactional(readOnly = true)
    public List<Mark> marks() {
        return codes.entrySet().stream().map(code -> new Mark(code.getKey().tag, code.getValue().get()))
                .filter(mark -> !mark.content().isEmpty()).toList();
    }
}
