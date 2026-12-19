package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * How long a post's text may be: site setting {@value #KEY} in characters, default {@value #DEFAULT} (about 200 lines of
 * 100 characters), so a huge paste is refused before it is stored. Pictures do not count: web editor images are files
 * with their own size limits and the document only names them (no inline base64 images are taken), and attachments
 * are files. With the web editor the count is the text people see (the editor's plain text), not its formatting; the
 * editor's document (JSON with its formatting) may separately be {@value #DOCUMENT_FACTOR} times the text.
 * Checked by {@link WithinContentLimit} on the post form (web and app). Usable in templates as
 * {@code @articleContentLimit}.
 */
@Component("articleContentLimit")
public class ArticleContentLimit extends TextLengthLimit {

    public static final String KEY = "article.max_content_length";
    public static final int DEFAULT = 20_000;
    public static final int MIN = 1_000;
    public static final int MAX = 200_000;
    /** How many characters of document JSON one character of text may take (the old fixed 300,000 for 20,000). */
    public static final int DOCUMENT_FACTOR = 15;
    /** Characters of a line, to tell people about how many lines the limit is. */
    static final int LINE = 100;

    public ArticleContentLimit(SiteSettingRepository settings,
                               @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        super(settings, settingsCacheTtl, KEY, DEFAULT, MIN, MAX, SettingGroups.BOARD, "게시글 본문 최대 글자 수");
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, MIN, MAX,
                "게시글 본문 최대 글자 수 (1000~200000, 기본 20000 = 한 줄 100자로 약 200줄). 이미지는 따로 제한하므로 세지 않음",
                "게시글 최대 글자 수는 1000~200000 사이의 정수로 입력하세요."));
    }

    @Override
    public String tooLong(int length) {
        return "내용은 " + formatted(maxLength()) + "자(약 " + lines() + "줄) 이하로 입력하세요. 지금 " + formatted(length)
                + "자입니다.";
    }

    /** The message when the web editor's document, with its formatting, is too big. */
    public String documentTooLong() {
        return "본문이 너무 깁니다. 글자는 " + formatted(maxLength()) + "자(약 " + lines()
                + "줄)까지입니다. 내용을 줄이거나 나누어 올려 주세요.";
    }

    /** The most characters a post's web editor document (JSON) may have. */
    public int maxDocumentLength() {
        return maxLength() * DOCUMENT_FACTOR;
    }

    /** About how many lines {@link #maxLength()} is. */
    public int lines() {
        return Math.max(1, maxLength() / LINE);
    }
}
