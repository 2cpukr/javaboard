package com.javaboard.service.mcp;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.HostList;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Settings group "MCP": whether AI apps may read the site without signing in ({@value #GUEST_KEY}) and as a signed-in
 * member ({@value #MEMBER_KEY}), both off by default, and how much one answer carries (post text, comments, list rows),
 * so an AI app never pulls a whole board in one call. Read through a short cache, emptied when saved.
 */
@Component
public class McpSettings implements SiteSettingDefinitions {

    public static final String GROUP = SettingGroups.MCP;
    public static final String GUEST_KEY = "mcp.guest_enabled";
    public static final String MEMBER_KEY = "mcp.member_enabled";
    public static final String CONTENT_KEY = "mcp.content_max_chars";
    public static final String COMMENTS_KEY = "mcp.comment_max";
    public static final String APPS_KEY = "mcp.allowed_app_hosts";
    public static final String BLOCKED_APPS_KEY = "mcp.blocked_app_hosts";
    static final int DEFAULT_CONTENT = 4000;
    static final int DEFAULT_COMMENTS = 30;

    private final CachedSetting<Boolean> guest;
    private final CachedSetting<Boolean> member;
    private final CachedSetting<Integer> content;
    private final CachedSetting<Integer> comments;
    private final CachedSetting<List<String>> apps;
    private final CachedSetting<List<String>> blockedApps;

    public McpSettings(SettingCache repository) {
        this.guest = repository.of(GUEST_KEY, value -> Optional.of(Boolean.parseBoolean(value)), false);
        this.member = repository.of(MEMBER_KEY, value -> Optional.of(Boolean.parseBoolean(value)), false);
        this.content = repository.of(CONTENT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 200, 20000, DEFAULT_CONTENT)), DEFAULT_CONTENT);
        this.comments = repository.of(COMMENTS_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, 100, DEFAULT_COMMENTS)), DEFAULT_COMMENTS);
        this.apps = repository.of(APPS_KEY, HostList::parse, List.of());
        this.blockedApps = repository.of(BLOCKED_APPS_KEY, HostList::parse, List.of());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MCP;
    }

    /** The switches first, then the limits, then the app lists (user decision 2026-12-22). */
    @Override
    public List<String> startingOrder() {
        return List.of(GUEST_KEY, MEMBER_KEY, COMMENTS_KEY, CONTENT_KEY, APPS_KEY, BLOCKED_APPS_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(GUEST_KEY, false,
                        "비회원 MCP 열기: AI 앱이 로그인 없이 /mcp/guest 주소로 비회원이 볼 수 있는 글을 읽음 (읽기만)"),
                SiteSettingDefinition.bool(MEMBER_KEY, false,
                        "회원 MCP 열기: 회원이 AI 앱을 허락하면(OAuth 로그인) /mcp/member 주소로 그 회원이 볼 수 있는 글을 읽음 (읽기만). 끄면 연결된 AI 앱도 바로 막힘"),
                SiteSettingDefinition.number(COMMENTS_KEY, DEFAULT_COMMENTS, 0, 100,
                        "MCP 글 읽기에 한 번에 주는 댓글 수(0~100, AI 앱은 다음 쪽을 다시 불러 읽음)", "0~100 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(CONTENT_KEY, DEFAULT_CONTENT, 200, 20000,
                        "MCP 글 본문 최대 글자 수(200~20000): 넘는 부분은 잘라서 주고 글 주소를 함께 줌",
                        "200~20000 사이의 정수여야 합니다."),
                new SiteSettingDefinition(APPS_KEY, "STRING", "",
                        "회원이 연결할 수 있는 AI 앱 (한 줄에 하나, 예: claude.ai — 하위 도메인 포함; 앱이 돌아갈 주소나 CIMD 앱 문서의 주소로 봄). 비우면 모든 앱",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "AI 앱은 한 줄에 하나씩 claude.ai처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."),
                new SiteSettingDefinition(BLOCKED_APPS_KEY, "STRING", "",
                        "회원이 연결할 수 없게 막을 AI 앱 (한 줄에 하나, 하위 도메인 포함, 허용 목록보다 먼저 봄). 이미 연결된 앱도 다음 요청부터 막힘. 비우면 막는 앱 없음. 비회원 MCP는 앱을 알 수 없어 막지 못함(끄거나 IP 차단)",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "AI 앱은 한 줄에 하나씩 claude.ai처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."));
    }

    public boolean guestEnabled() {
        return guest.get();
    }

    public boolean memberEnabled() {
        return member.get();
    }

    public int contentMaxChars() {
        return content.get();
    }

    /**
     * Whether members may connect an AI app that returns to {@code redirectHost} (or whose document is on
     * {@code documentHost}): not on the blocked list, and on the allowed one when there is one.
     */
    public boolean allowsApp(String redirectHost, String documentHost) {
        if (blocksApp(Arrays.asList(redirectHost, documentHost))) {
            return false;
        }
        var hosts = apps.get();
        return hosts.isEmpty() || HostList.covers(hosts, redirectHost) || HostList.covers(hosts, documentHost);
    }

    /** Whether any of an app's addresses ({@code null}s skipped) is on the blocked list. */
    public boolean blocksApp(Collection<String> hosts) {
        var blocked = blockedApps.get();
        return !blocked.isEmpty() && hosts.stream().anyMatch(host -> HostList.covers(blocked, host));
    }

    public boolean blocksAnyApp() {
        return !blockedApps.get().isEmpty();
    }

    public int commentMax() {
        return comments.get();
    }
}
