package com.javaboard.service.footer;

import com.javaboard.service.settings.SettingGroups;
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
 *   <li>{@value #LINKS}: the footer links, one {@code name | link} per line (seeded with the policy documents,
 *   {@link #DEFAULT_LINKS}); {@code **name**} shows it in bold (the privacy policy) and an empty line starts a new row.</li>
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
    /** The links a site starts with: the policy documents ({@code /policies/<id>}), the privacy policy in bold. */
    public static final String DEFAULT_LINKS = """
            이용약관 | /policies/terms
            **개인정보처리방침** | /policies/privacy
            이메일무단수집거부 | /policies/email_refusal""";
    private static final Pattern LINK = Pattern.compile(".*\\S.*\\|\\s*(/\\S*|https?://\\S+)");

    private final CachedSetting<List<String>> links;
    private final CachedSetting<List<String>> text;
    private final CachedSetting<List<String>> top;

    public FooterExtras(SiteSettingRepository settings, @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.links = new CachedSetting<>(settings, LINKS, value -> Optional.of(linkLines(value)), List.of(), ttl);
        this.text = new CachedSetting<>(settings, TEXT, value -> Optional.of(lines(value)), List.of(), ttl);
        this.top = new CachedSetting<>(settings, TOP, value -> Optional.of(lines(value)), List.of(), ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(LINKS, "STRING", DEFAULT_LINKS, "바닥글 링크(한 줄에 \"이름 | 링크\", 순서대로; "
                        + "**이름**은 굵게, 빈 줄은 다음 줄로 넘김)",
                        value -> linkLines(value).stream().allMatch(line -> line.isEmpty() || LINK.matcher(line).matches())
                                ? Optional.of(String.join("\n", linkLines(value))) : Optional.empty(),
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
        var newRow = false;
        for (var line : links.get()) {
            if (line.isEmpty()) {
                newRow = !result.isEmpty();
                continue;
            }
            var bar = line.indexOf('|');
            var name = line.substring(0, bar).strip();
            var bold = name.length() > 4 && name.startsWith("**") && name.endsWith("**");
            result.add(new FooterLink(bold ? name.substring(2, name.length() - 2).strip() : name,
                    line.substring(bar + 1).strip(), bold, 100 + result.size(), newRow));
            newRow = false;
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

    /** The link lines, stripped, keeping one empty line between rows (none at the start or end). */
    private static List<String> linkLines(String value) {
        var result = new ArrayList<String>();
        for (var line : value == null ? List.<String>of() : value.lines().map(String::strip).toList()) {
            if (!line.isEmpty() || (!result.isEmpty() && !result.getLast().isEmpty())) {
                result.add(line);
            }
        }
        if (!result.isEmpty() && result.getLast().isEmpty()) {
            result.removeLast();
        }
        return List.copyOf(result);
    }

    private static List<String> lines(String value) {
        return value == null ? List.of() : value.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }
}
