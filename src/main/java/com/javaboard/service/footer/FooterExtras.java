package com.javaboard.service.footer;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What the administrator adds to the site footer (site settings, group 사이트):
 * <ul>
 *   <li>{@value #LINKS}: more links after the policy documents, one {@code name | link} per line (e.g. 책임한계와 법적고지).</li>
 *   <li>{@value #TEXT}: plain text lines (company, contact), shown as written.</li>
 *   <li>{@value #TOP}: a line of items above the links, one per line: {@code name | link} (e.g. a guide post, the
 *   notice board) or plain text (e.g. the contact address); a site's footer may add the visitor count.</li>
 * </ul>
 * Settings are kept in memory, so a page adds no query.
 */
@Component
public class FooterExtras implements FooterLinkSource, SiteSettingDefinitions {

    public static final String LINKS = "footer.links";
    public static final String TEXT = "footer.text";
    public static final String TOP = "footer.top";
    private static final Pattern LINK = Pattern.compile(".*\\S.*\\|\\s*(/\\S*|https?://\\S+)");

    private final CachedSetting<List<String>> links;
    private final CachedSetting<List<String>> text;
    private final CachedSetting<List<String>> top;

    public FooterExtras(SiteSettingRepository settings, @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.links = new CachedSetting<>(settings, LINKS, value -> Optional.of(lines(value)), List.of(), ttl);
        this.text = new CachedSetting<>(settings, TEXT, value -> Optional.of(lines(value)), List.of(), ttl);
        this.top = new CachedSetting<>(settings, TOP, value -> Optional.of(lines(value)), List.of(), ttl);
    }

    @Override
    public String settingGroup() {
        return "사이트";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(LINKS, "STRING", "", "바닥글에 더할 링크(한 줄에 \"이름 | 링크\", 약관 링크 뒤에 순서대로)",
                        value -> lines(value).stream().allMatch(line -> LINK.matcher(line).matches())
                                ? Optional.of(String.join("\n", lines(value))) : Optional.empty(),
                        "줄마다 \"이름 | 링크\"(링크는 /로 시작하거나 http(s):// 주소)를 쓰세요."),
                SiteSettingDefinition.text(TEXT, "", "바닥글 글자(회사·연락처 등, 줄마다 그대로 보임)"),
                new SiteSettingDefinition(TOP, "STRING", "", "바닥글 맨 윗줄 항목(한 줄에 하나, 순서대로): \"이름 | 링크\"(예: 공지사항 | /boards/notice) 또는 그냥 글자(예: 제휴 문의 이메일)",
                        value -> lines(value).stream().allMatch(line -> !line.contains("|") || LINK.matcher(line).matches())
                                ? Optional.of(String.join("\n", lines(value))) : Optional.empty(),
                        "링크는 \"이름 | 링크\"(링크는 /로 시작하거나 http(s):// 주소)로 쓰세요."));
    }

    @Override
    public List<FooterLink> footerLinks() {
        var result = new ArrayList<FooterLink>();
        var entries = links.get();
        for (int i = 0; i < entries.size(); i++) {
            var bar = entries.get(i).indexOf('|');
            result.add(new FooterLink(entries.get(i).substring(0, bar).strip(), entries.get(i).substring(bar + 1).strip(), false, 100 + i));
        }
        return result;
    }

    /** The footer text lines. */
    public List<String> text() {
        return text.get();
    }

    /** One item of the top line: a link ({@code href} set) or plain text ({@code href} null). */
    public record Item(String text, String href) {
    }

    /** The top line's items, in order. */
    public List<Item> top() {
        return top.get().stream().map(line -> {
            var bar = line.indexOf('|');
            return bar < 0 ? new Item(line, null) : new Item(line.substring(0, bar).strip(), line.substring(bar + 1).strip());
        }).toList();
    }

    private static List<String> lines(String value) {
        return value == null ? List.of() : value.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }
}
