package com.javaboard.service.mcp;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.block.RobotsTxt;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The text served at {@code /llms.txt} (setting {@value #KEY}, changed on the settings screen): the site in short for
 * AI services, in the form of <a href="https://llmstxt.org">llmstxt.org</a> (Markdown that starts with the site's
 * name). Its marks are filled in at every request from what is kept in memory: the site's name and description, and the
 * boards a visitor sees that administrators left open to AI ({@link McpBoards}). Whoever asks, a member too, gets a
 * visitor's boards. Empty: the address has no page.
 */
@Component
public class LlmsTxt implements SiteSettingDefinitions {

    public static final String KEY = "seo.llms_txt";
    static final String NAME = "{사이트 이름}";
    static final String DESCRIPTION = "{사이트 설명}";
    static final String BOARDS = "{게시판 목록}";
    static final String DEFAULT = String.join("\n", "# " + NAME, "", "> " + DESCRIPTION, "", BOARDS);
    static final String INVALID = "llms.txt는 첫 줄이 \"# 사이트 이름\"이어야 하고 %,d자까지 쓸 수 있습니다.".formatted(RobotsTxt.MAX_LENGTH);
    private static final Pattern MARK = Pattern.compile(
            List.of(NAME, DESCRIPTION, BOARDS).stream().map(Pattern::quote).collect(Collectors.joining("|")));
    /** What Markdown would read as a link or an end of line in a name. */
    private static final Pattern IN_LINKS = Pattern.compile("[\\\\\\[\\]]");

    private final CachedSetting<String> text;
    private final GeneralSiteSettings site;
    private final McpBoards boards;
    private final SiteAddress address;

    public LlmsTxt(SettingCache cache, GeneralSiteSettings site, McpBoards boards, SiteAddress address) {
        this.text = cache.of(KEY, LlmsTxt::normalize, DEFAULT);
        this.site = site;
        this.boards = boards;
        this.address = address;
    }

    /** Tidied like robots.txt; empty when it is too long or does not start with the name, all the form asks for. */
    static Optional<String> normalize(String value) {
        return RobotsTxt.normalize(value).filter(lines -> lines.isEmpty() || lines.startsWith("# "));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT,
                "/llms.txt 내용. AI에게 이 사이트를 소개하는 글(마크다운). " + NAME + ", " + DESCRIPTION + ", " + BOARDS
                        + "은 저절로 채워지고, 게시판은 비회원이 볼 수 있고 AI에 열어 둔 것만 나옴. 비우면 /llms.txt가 없음",
                LlmsTxt::normalize, INVALID));
    }

    /** What {@code /llms.txt} says to this request, or an empty string when the site has none. */
    @Transactional(readOnly = true)
    public String text() {
        return MARK.matcher(text.get()).replaceAll(mark -> Matcher.quoteReplacement(filled(mark)));
    }

    private String filled(MatchResult mark) {
        return switch (mark.group()) {
            case NAME -> oneLine(site.title());
            case DESCRIPTION -> oneLine(site.description());
            default -> boardList();
        };
    }

    /** Each group a section, each board a link, as the form's lists of links are. */
    private String boardList() {
        var base = address.current();
        return boards.listed(null).stream().map(group -> "## " + oneLine(group.groupName()) + "\n\n"
                + group.boards().stream().map(board -> link(base, board)).collect(Collectors.joining("\n")))
                .collect(Collectors.joining("\n\n"));
    }

    private static String link(String base, BoardMenu.Item board) {
        return "- [" + IN_LINKS.matcher(oneLine(board.name())).replaceAll("\\\\$0") + "](" + base + "/boards/" + board.code() + ")";
    }

    private static String oneLine(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }
}
