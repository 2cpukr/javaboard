package com.javaboard.service.board;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The app's board tab, set apart from the web home page (a phone is used differently): which boards show their newest
 * posts ({@value #BOARDS_KEY}, empty = the boards of the web home page) and how many posts each shows
 * ({@value #POSTS_KEY}).
 */
@Component
public class AppHomeLayout implements SiteSettingDefinitions {

    public static final String BOARDS_KEY = "app.home_boards";
    public static final String POSTS_KEY = "app.home_posts";

    /** At most what the home page keeps of each board ({@code BoardHomeService.RECENT}). */
    private static final NumberSetting POSTS = new NumberSetting(POSTS_KEY, 3, 1, 10);

    private final CachedSetting<List<String>> boards;
    private final CachedSetting<Integer> posts;

    public AppHomeLayout(SettingCache cache, @Value("${javaboard.app.settings-cache-ttl:30s}") Duration cacheTtl) {
        this.boards = cache.of(BOARDS_KEY, value -> Optional.of(SiteMenu.lines(value)), List.of(), cacheTtl);
        this.posts = cache.number(POSTS, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.APP;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(BOARDS_KEY, "STRING", "",
                        "앱 게시판 탭에서 최근 글을 보일 게시판(한 줄에 게시판 코드 하나, 메뉴 순서로 보임). 비우면 웹 첫 화면과 같은 게시판",
                        SiteMenu::codeLines,
                        "줄마다 게시판 코드를 하나씩 쓰세요."),
                POSTS.definition("앱 게시판 탭에서 게시판마다 보일 최근 글 수(1~10)",
                        "앱 게시판마다 보일 글 수는 1~10 사이의 정수여야 합니다."));
    }

    /** The boards (codes) the app shows; empty means those of the web home page. */
    public Set<String> boards() {
        return new LinkedHashSet<>(boards.get());
    }

    public int posts() {
        return posts.get();
    }
}
