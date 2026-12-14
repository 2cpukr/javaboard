package com.javaboard.service.board;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How long a post's text may be: site setting {@value #KEY} in characters, default {@value #DEFAULT} (about 200 lines of
 * 100 characters), so a huge paste is refused before it is stored. Pictures do not count: web editor images are files
 * with their own size limits and the document only names them (no inline base64 images are taken), and attachments
 * are files. The web editor's document (JSON with its formatting) may be {@value #DOCUMENT_FACTOR} times the text.
 * Checked by {@link WithinContentLimit} on the post form (web and app), and on the text made from an editor document.
 * Usable in templates as {@code @articleContentLimit}.
 */
@Component("articleContentLimit")
public class ArticleContentLimit implements SiteSettingDefinitions {

    public static final String KEY = "article.max_content_length";
    public static final int DEFAULT = 20_000;
    public static final int MIN = 1_000;
    public static final int MAX = 200_000;
    /** How many characters of document JSON one character of text may take (the old fixed 300,000 for 20,000). */
    public static final int DOCUMENT_FACTOR = 15;
    /** Characters of a line, to tell people about how many lines the limit is. */
    static final int LINE = 100;

    private final CachedSetting<Integer> setting;

    public ArticleContentLimit(SiteSettingRepository settings,
                               @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.setting = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return "게시판";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, MIN, MAX,
                "게시글 본문 최대 글자 수 (1000~200000, 기본 20000 = 한 줄 100자로 약 200줄). 이미지는 따로 제한하므로 세지 않음",
                "게시글 최대 글자 수는 1000~200000 사이의 정수로 입력하세요."));
    }

    /** The most characters a post's text may have. */
    public int maxLength() {
        return setting.get();
    }

    /** The most characters a post's web editor document (JSON) may have. */
    public int maxDocumentLength() {
        return maxLength() * DOCUMENT_FACTOR;
    }

    /** About how many lines {@link #maxLength()} is. */
    public int lines() {
        return Math.max(1, maxLength() / LINE);
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            setting.evict();
        }
    }
}
