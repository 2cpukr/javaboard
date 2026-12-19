package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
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

/**
 * Where the home page widgets go, when the administrator places them (site settings {@value #LEFT}, {@value #RIGHT}):
 * two columns, one entry per line, top to bottom, {@value #RECENT} (the newest posts of every board) or a board code
 * (its home widget, so the board must be on the home page). Both empty: the default home page (newest posts, then
 * every widget by board group). Uses the widgets {@link BoardHomeService} already built, so it needs no query.
 */
@Component
public class HomeLayout implements SiteSettingDefinitions {

    public static final String LEFT = "home.left";
    public static final String RIGHT = "home.right";
    public static final String RECENT = "recent";

    private final CachedSetting<List<String>> left;
    private final CachedSetting<List<String>> right;

    public HomeLayout(SiteSettingRepository settings, @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.left = new CachedSetting<>(settings, LEFT, value -> Optional.of(SiteMenu.lines(value)), List.of(), ttl);
        this.right = new CachedSetting<>(settings, RIGHT, value -> Optional.of(SiteMenu.lines(value)), List.of(), ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(column(LEFT, "첫 화면 왼쪽 칸(한 줄에 하나, 위에서부터): recent(전체 최근 글) 또는 게시판 코드. 왼쪽·오른쪽 모두 비우면 기본 첫 화면"),
                column(RIGHT, "첫 화면 오른쪽 칸(한 줄에 하나, 위에서부터): recent(전체 최근 글) 또는 게시판 코드"));
    }

    private static SiteSettingDefinition column(String key, String description) {
        return new SiteSettingDefinition(key, "STRING", "", description,
                value -> SiteMenu.lines(value).stream().allMatch(line -> SiteMenu.CODE.matcher(line).matches())
                        ? Optional.of(String.join("\n", SiteMenu.lines(value))) : Optional.empty(),
                "줄마다 recent나 게시판 코드를 쓰세요.");
    }

    /** One place of a column: the newest posts ({@code recent}) or a board's widget. */
    public record Cell(boolean recent, BoardHomeService.Widget widget) {
    }

    /** The two columns (left, right) for this home page; null when nothing is placed (the default home page). */
    public List<List<Cell>> columns(BoardHomeService.Home home) {
        var leftLines = left.get();
        var rightLines = right.get();
        if (leftLines.isEmpty() && rightLines.isEmpty()) {
            return null;
        }
        var widgets = new LinkedHashMap<String, BoardHomeService.Widget>();
        home.groups().forEach(group -> group.widgets().forEach(widget -> widgets.put(widget.board().code(), widget)));
        return List.of(cells(leftLines, widgets), cells(rightLines, widgets));
    }

    private static List<Cell> cells(List<String> lines, LinkedHashMap<String, BoardHomeService.Widget> widgets) {
        var cells = new ArrayList<Cell>();
        for (var line : lines) {
            if (RECENT.equals(line)) {
                cells.add(new Cell(true, null));
            } else if (widgets.containsKey(line)) {
                cells.add(new Cell(false, widgets.get(line)));
            }
        }
        return cells;
    }
}
