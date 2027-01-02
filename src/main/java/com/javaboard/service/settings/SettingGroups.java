package com.javaboard.service.settings;

import java.util.List;
import java.util.Set;

/**
 * The settings screen's starting groups, by what an administrator looks for (사용자 요청 2026-12-19: 기능·관심별로).
 * A setting owner returns one of these from {@link SiteSettingDefinitions#settingGroup()}; {@link #ORDER} is the order
 * the groups are made in on a new database (a site's own group goes after them, by name, and {@link #ELSEWHERE} last). Administrators may still
 * rename, reorder and regroup afterwards.
 */
public final class SettingGroups {

    public static final String SITE = "사이트 기본";
    public static final String ANALYTICS = "애널리틱스";
    public static final String LAYOUT = "화면 구성";
    public static final String BANNER = "배너";
    public static final String COLLECTION = "모음";
    public static final String BOARD = "글·댓글·검색";
    public static final String AI = "AI";
    public static final String ATTACHMENT = "첨부·이미지";
    public static final String POSTING = "작성 제한·금지어";
    public static final String NEW_MEMBER = "새 회원";
    public static final String REPORT = "신고·차단";
    public static final String MEMBER = "회원";
    public static final String MESSAGE = "쪽지";
    public static final String POINT = "포인트";
    public static final String ATTENDANCE = "출석체크";
    public static final String MINI_GAME = "미니 게임";
    public static final String LOGIN = "로그인·계정 보안";
    public static final String MAIL = "메일·인증";
    public static final String POLICY = "약관·마케팅";
    public static final String BOT = "봇 차단";
    public static final String RATE_LIMIT = "스로틀링";
    public static final String APP = "앱";
    public static final String MCP = "MCP";
    public static final String ALERT = "긴급 알림";
    public static final String KEEPING = "보관 기간";
    public static final String SERVER = "서버·DB";

    /**
     * The one group of all whose settings are only changed on the feature's own screen ({@link #ON_OWN_SCREEN}), after
     * every other: the settings screen just shows them, with a link there (user decision 2027-01-02).
     */
    public static final String ELSEWHERE = "다른 화면의 설정";

    public static final List<String> ORDER = List.of(SITE, ANALYTICS, LAYOUT, BANNER, COLLECTION, BOARD, AI, ATTACHMENT,
            POSTING, NEW_MEMBER, REPORT, MEMBER, MESSAGE, POINT, ATTENDANCE, MINI_GAME, LOGIN, MAIL, POLICY, BOT, RATE_LIMIT,
            APP, MCP, ALERT, KEEPING, SERVER);

    /** What an owner names though nothing of it is changed on the settings screen: it is shown in {@link #ELSEWHERE}. */
    private static final Set<String> ON_OWN_SCREEN = Set.of(AI, ATTENDANCE, MINI_GAME, POLICY, BOT, MCP, ALERT);

    /**
     * Groups whose settings only super administrators see and change
     * ({@link SiteSettingDefinitions#superAdminOnly}): they take down what protects the site, erase its records, open it
     * to outside apps, can stop it, or (AI, 2026-12-29) cost money (user decision 2026-12-23).
     */
    static final Set<String> SUPER_ADMIN_ONLY = Set.of(AI, LOGIN, MAIL, RATE_LIMIT, MCP, ALERT, KEEPING, SERVER);

    private SettingGroups() {
    }

    /** The group on the settings screen for what an owner names. */
    static String shown(String name) {
        return ON_OWN_SCREEN.contains(name) ? ELSEWHERE : name;
    }

    /** Where a group goes among the starting groups: its place in {@link #ORDER}, a site's own after them, {@link #ELSEWHERE} last. */
    public static int rank(String name) {
        if (name.equals(ELSEWHERE)) {
            return ORDER.size() + 1;
        }
        int index = ORDER.indexOf(name);
        return index < 0 ? ORDER.size() : index;
    }
}
