package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The sidebar menu bar the administrator arranges (site setting {@value #KEY}): one entry per line, top to bottom, a
 * board code ({@code free}) or {@code name | link} ({@code 출석체크 | /attendance}, a path or an http(s) address); a line
 * {@code # name} starts a group whose entries follow (shown under its title), entries before any group stand alone. Boards
 * not listed stay out of the menu bar (they still exist), and boards the viewer may not read are left out. Empty: the
 * default menu of every readable board by group. Wide screens always show it; phones open it with the 메뉴 button
 * (fragments/sidebar-parts :: menu). Kept in memory, so it needs no query.
 */
@Component
public class SiteMenu implements SiteSettingDefinitions {

    public static final String KEY = "site.menu";
    static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{1,50}");
    private static final Pattern LINK = Pattern.compile("/\\S*|https?://\\S+");

    private final CachedSetting<List<String>> lines;

    public SiteMenu(SettingCache settings, @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.lines = settings.of(KEY, value -> Optional.of(lines(value)), List.of(), ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "사이드바 메뉴바(한 줄에 하나, 순서대로): 게시판 코드, \"이름 | 링크\"(예: 출석체크 | /attendance), 그룹은 \"# 그룹 이름\" 줄 아래에. 적지 않은 게시판은 안 보임, 비우면 모든 게시판. 휴대폰은 \"메뉴\" 버튼으로 엶",
                value -> valid(value) ? Optional.of(String.join("\n", lines(value))) : Optional.empty(),
                "줄마다 게시판 코드, \"이름 | 링크\"(링크는 /로 시작하거나 http(s):// 주소), \"# 그룹 이름\"을 쓰세요."));
    }

    /** One entry of the menu bar: its name and address; {@code board} is the board code, null for a link. */
    public record Link(String name, String href, String board) {
    }

    /** Entries under a group title; {@code name} is null for the entries before the first group. */
    public record Group(String name, List<Link> links) {
    }

    /**
     * The menu bar for a viewer who may read {@code readable}, by group (groups left empty are dropped); null when it
     * is not arranged (the default menu shows). A page drawn without the layout's model (an error page) passes null
     * for {@code readable}: no boards, only the menu's own links.
     */
    public List<Group> groups(List<BoardMenu> readable) {
        var entries = lines.get();
        if (entries.isEmpty()) {
            return null;
        }
        var boards = new LinkedHashMap<String, BoardMenu.Item>();
        (readable == null ? List.<BoardMenu>of() : readable).forEach(group -> group.boards().forEach(board -> boards.put(board.code(), board)));
        var groups = new ArrayList<Group>();
        var current = new Group(null, new ArrayList<>());
        for (var entry : entries) {
            if (entry.startsWith("#")) {
                add(groups, current);
                current = new Group(entry.substring(1).strip(), new ArrayList<>());
                continue;
            }
            var bar = entry.indexOf('|');
            if (bar >= 0) {
                current.links().add(new Link(entry.substring(0, bar).strip(), entry.substring(bar + 1).strip(), null));
            } else if (boards.containsKey(entry)) {
                var board = boards.get(entry);
                current.links().add(new Link(board.name(), "/boards/" + board.code(), board.code()));
            }
        }
        add(groups, current);
        return groups;
    }

    private static void add(List<Group> groups, Group group) {
        if (!group.links().isEmpty()) {
            groups.add(new Group(group.name(), List.copyOf(group.links())));
        }
    }

    static boolean valid(String value) {
        for (var line : lines(value)) {
            if (line.startsWith("#")) {
                if (line.substring(1).isBlank()) {
                    return false;
                }
                continue;
            }
            var bar = line.indexOf('|');
            if (bar < 0 ? !CODE.matcher(line).matches()
                    : line.substring(0, bar).isBlank() || !LINK.matcher(line.substring(bar + 1).strip()).matches()) {
                return false;
            }
        }
        return true;
    }

    static List<String> lines(String value) {
        return value == null ? List.of() : value.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    /** One code per line ({@code recent}, {@code popular} or a board code): the lines joined, or empty if one is not a code. */
    static Optional<String> codeLines(String value) {
        var lines = lines(value);
        return lines.stream().allMatch(line -> CODE.matcher(line).matches())
                ? Optional.of(String.join("\n", lines)) : Optional.empty();
    }
}
