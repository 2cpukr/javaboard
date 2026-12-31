package com.javaboard.service.mcp;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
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

/**
 * Settings group "MCP": whether AI apps may read the site without signing in ({@value #GUEST_KEY}) and as a signed-in
 * member ({@value #MEMBER_KEY}), and write for that member ({@value #MEMBER_WRITE_KEY}, only while members may read), all
 * off by default, and how much one answer carries (post text, comments, list rows),
 * so an AI app never pulls a whole board in one call. Read through a short cache, emptied when saved.
 */
@Component
public class McpSettings implements SiteSettingDefinitions {

    public static final String GROUP = SettingGroups.MCP;
    public static final String GUEST_KEY = "mcp.guest_enabled";
    public static final String MEMBER_KEY = "mcp.member_enabled";
    public static final String MEMBER_WRITE_KEY = "mcp.member_write_enabled";
    public static final String CONTENT_KEY = "mcp.content_max_chars";
    public static final String COMMENTS_KEY = "mcp.comment_max";
    public static final String APPS_KEY = "mcp.allowed_app_hosts";
    public static final String BLOCKED_APPS_KEY = "mcp.blocked_app_hosts";
    public static final String WRITE_APPS_KEY = "mcp.member_write_app_hosts";
    /** Claude and ChatGPT: the apps members may let write until an administrator lists others (user decision 2026-12-27). */
    static final List<String> STARTING_WRITE_APPS = List.of("claude.ai", "claude.com", "chatgpt.com");
    private static final NumberSetting COMMENTS = new NumberSetting(COMMENTS_KEY, 30, 0, 100);
    private static final NumberSetting CONTENT = new NumberSetting(CONTENT_KEY, 4000, 200, 20000);
    private static final SiteSettingDefinition GUEST = SiteSettingDefinition.bool(GUEST_KEY, false,
            "비회원 MCP 읽기: AI 앱이 로그인 없이 /mcp/guest 주소로 비회원이 볼 수 있는 글을 읽음 (비회원은 쓰기 없음)");
    private static final SiteSettingDefinition MEMBER = SiteSettingDefinition.bool(MEMBER_KEY, false,
            "회원 MCP 읽기: 회원이 AI 앱을 허락하면(OAuth 로그인) /mcp/member 주소로 그 회원이 볼 수 있는 글과 자기 알림·쓴 글을 읽음(관리자 계정은 연결 못 함). 끄면 연결된 AI 앱도 바로 막힘(쓰기도)");
    private static final SiteSettingDefinition MEMBER_WRITE = SiteSettingDefinition.bool(MEMBER_WRITE_KEY, false,
            "회원 MCP 쓰기: 회원이 쓰기도 허락한 AI 앱이 AI 연결 (MCP) 화면에서 쓰기를 연 게시판에 새 글과 댓글을 바로 올림. 회원 MCP 읽기가 켜져 있을 때만 동작하고, 끄면 바로 멈춤");

    private final CachedSetting<Boolean> guest;
    private final CachedSetting<Boolean> member;
    private final CachedSetting<Boolean> memberWrite;
    private final CachedSetting<Integer> content;
    private final CachedSetting<Integer> comments;
    private final CachedSetting<List<String>> apps;
    private final CachedSetting<List<String>> blockedApps;
    private final CachedSetting<List<String>> writeApps;

    public McpSettings(SettingCache repository) {
        this.guest = repository.flag(GUEST);
        this.member = repository.flag(MEMBER);
        this.memberWrite = repository.flag(MEMBER_WRITE);
        this.content = repository.number(CONTENT);
        this.comments = repository.number(COMMENTS);
        this.apps = repository.of(APPS_KEY, HostList::parse, List.of());
        this.blockedApps = repository.of(BLOCKED_APPS_KEY, HostList::parse, List.of());
        this.writeApps = repository.of(WRITE_APPS_KEY, HostList::parse, STARTING_WRITE_APPS);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MCP;
    }

    @Override
    public String settingsPage() {
        return McpAdminService.PAGE;
    }

    /** The switches first, then the limits, then the app lists (user decision 2026-12-22). */
    @Override
    public List<String> startingOrder() {
        return List.of(GUEST_KEY, MEMBER_KEY, MEMBER_WRITE_KEY, COMMENTS_KEY, CONTENT_KEY, APPS_KEY, BLOCKED_APPS_KEY,
                WRITE_APPS_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                GUEST,
                MEMBER,
                MEMBER_WRITE,
                COMMENTS.definition(
                        "MCP 글 읽기에 한 번에 주는 댓글 수(0~100, AI 앱은 다음 쪽을 다시 불러 읽음)", "0~100 사이의 정수여야 합니다."),
                CONTENT.definition(
                        "MCP 글 본문을 한 번에 주는 글자 수(200~20000): 더 긴 글은 AI 앱이 다음 부분을 다시 불러 이어 읽음",
                        "200~20000 사이의 정수여야 합니다."),
                new SiteSettingDefinition(APPS_KEY, "STRING", "",
                        "회원이 연결할 수 있는 AI 앱 (한 줄에 하나, 예: claude.ai — 하위 도메인 포함; 앱이 돌아갈 주소나 CIMD 앱 문서의 주소로 봄). 비우면 모든 앱",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "AI 앱은 한 줄에 하나씩 claude.ai처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."),
                new SiteSettingDefinition(BLOCKED_APPS_KEY, "STRING", "",
                        "회원이 연결할 수 없게 막을 AI 앱 (한 줄에 하나, 하위 도메인 포함, 허용 목록보다 먼저 봄). 이미 연결된 앱도 다음 요청부터 막힘. 비우면 막는 앱 없음. 비회원 MCP는 앱을 알 수 없어 막지 못함(끄거나 IP 차단)",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "AI 앱은 한 줄에 하나씩 claude.ai처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."),
                new SiteSettingDefinition(WRITE_APPS_KEY, "STRING", SettingLines.join(STARTING_WRITE_APPS),
                        "회원이 쓰기를 허락할 수 있는 AI 앱 (한 줄에 하나, 하위 도메인 포함, 처음 값은 Claude와 ChatGPT). 여기 없는 앱은 읽기만 할 수 있고, 빼면 이미 허락한 앱도 다음 요청부터 못 씀. 비우면 모든 앱",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "AI 앱은 한 줄에 하나씩 claude.ai처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."));
    }

    public boolean guestEnabled() {
        return guest.get();
    }

    public boolean memberEnabled() {
        return member.get();
    }

    /** Whether AI apps may write for members who let them; never while members' MCP is closed. */
    public boolean memberWriteEnabled() {
        return member.get() && memberWrite.get();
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

    /** The sites whose AI apps members may let write; empty: any app's. */
    List<String> writeApps() {
        return writeApps.get();
    }

    public boolean blocksAnyApp() {
        return !blockedApps.get().isEmpty();
    }

    public int commentMax() {
        return comments.get();
    }
}
