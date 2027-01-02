package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.domain.settings.SiteSettingGroup;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings screen arranged in groups: the settings the code declares start in their owners' groups and may be
 * moved and changed (value only); no other key is saved, shown or moved. Groups are made, renamed, moved and deleted
 * (their settings go to 미분류). Settings moved are put back; stray rows start with "layout." and groups with "배치"
 * (contexts are shared).
 */
class SiteSettingLayoutTest extends AdminWebTestSupport {

    @Autowired
    private SiteSettingGroupRepository groups;

    @AfterEach
    void cleanUp() {
        repository.findAll().stream().filter(setting -> setting.getSettingKey().startsWith("layout."))
                .forEach(repository::delete);
        groups.findAll().stream().filter(group -> group.getName().startsWith("배치")).forEach(groups::delete);
    }

    private HttpResponse<String> send(String method, String path, String body) throws IOException, InterruptedException {
        return sendJson(method, path, "test-admin", "test-password", body);
    }

    /** As a super administrator sees it: every setting (others see those of the menus they may open). */
    private String page() throws IOException, InterruptedException {
        var response = send(request(PAGE, "test-super-admin").setHeader("Accept", "text/html"));
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private Long groupOf(String key) {
        return repository.findById(key).map(SiteSetting::getGroupId).orElse(null);
    }

    private String groupName(String key) {
        return groups.findById(groupOf(key)).orElseThrow().getName();
    }

    private List<String> keysIn(Long groupId) {
        return repository.findInGroup(groupId).stream().map(SiteSetting::getSettingKey).toList();
    }

    private Long createGroup(String name) throws Exception {
        var response = send("POST", PATH + "/groups", "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    @Test
    void systemSettingsStartInTheirOwnersGroupsAndThePageShowsThemInOrder() throws Exception {
        assertThat(groupName("message.page_size")).isEqualTo("쪽지");
        assertThat(groupName("notification.retention_days")).isEqualTo("보관 기간");
        assertThat(groupName("site.title")).isEqualTo("사이트 기본");
        assertThat(groupName("analytics.script")).isEqualTo("애널리틱스");
        assertThat(groupName("seo.llms_txt")).isEqualTo("사이트 기본");
        assertThat(groupName("app.rate_limits")).isEqualTo("스로틀링");
        assertThat(groupName("mcp.guest_rate_limits")).isEqualTo("스로틀링");
        assertThat(groupName("security.failure_cooldown_minutes")).isEqualTo("스로틀링");
        assertThat(keysIn(groupOf("db.slow_query_seconds"))).containsExactly("db.slow_query_seconds",
                "db.lock_timeout_seconds", "db.statement_timeout_seconds", "traffic.visitor_cache_seconds",
                "traffic.busy_visitor_cache_seconds", "search.concurrent_limit", "traffic.busy_concurrent_searches",
                "attachment.thumbnail_concurrency", "board.count_cache_minutes", "member.unread_sync_hours");
        assertThat(groupName("db.slow_query_seconds")).isEqualTo("서버·DB");
        assertThat(groupName("agent_stats.retention_days")).isEqualTo("보관 기간");
        assertThat(groupName("word_filter.nickname")).isEqualTo("작성 제한·금지어");
        assertThat(keysIn(groupOf("posting.new_member_days"))).as("새 회원").containsExactly("posting.article_wait",
                "posting.comment_wait", "posting.message_wait", "report.member_days", "block.member_days",
                "posting.new_member_days", "posting.article_new_member_limits", "posting.comment_new_member_limits",
                "posting.new_member_message_daily_limit");
        assertThat(groupName("report.min_points")).isEqualTo("신고·차단");
        assertThat(groupName("block.min_level")).isEqualTo("신고·차단");
        assertThat(groupName("posting.article_limits")).isEqualTo("작성 제한·금지어");
        assertThat(keysIn(groupOf("message.page_size"))).containsExactly("message.daily_send_limit",
                "message.max_length", "message.photo_enabled", "message.photo_max_count", "message.photo_max_mb",
                "message.page_size", "message.compose_notice", "message.retention_months",
                "message.keep_limit");
        assertThat(groupName("banner.hover_effects")).isEqualTo("배너");
        assertThat(keysIn(groupOf("banner.hover_effects"))).containsExactly("banner.ads_txt", "banner.app_ads_txt", "banner.blocked_notice", "banner.hover_effects",
                "banner.slots_fixed", "banner.slots_off", "banner.stats_flush_seconds");
        assertThat(groupName("site.collection_enabled")).isEqualTo("모음");
        assertThat(keysIn(groupOf("site.collection_enabled"))).containsExactly("member.collection_enabled",
                "site.collection_enabled", "home.first_page", "home.first_page_for");
        // What is only changed on a feature's own screen is together, a feature after the other.
        assertThat(keysIn(groupOf("seo.robots_txt")).stream().map(key -> key.substring(0, key.indexOf('.'))).distinct())
                .containsExactly("ad_check", "ai", "ai_answer", "link_summary", "today_links", "attendance", "minigame",
                        "marketing", "policy", "bot_block", "seo", "turnstile", "mcp", "alert");

        var html = page();
        assertThat(html).satisfies(inOrder("class=\"group-name ", ">사이트 기본</h2>", "data-key=\"site.icon\"",
                "data-key=\"site.title\"", "data-key=\"site.description\""));
        // The starting groups come by what an administrator looks for (SettingGroups.ORDER).
        assertThat(html).satisfies(inOrder(Stream.of("사이트 기본", "애널리틱스", "화면 구성", "배너", "모음", "글·댓글·검색", "첨부·이미지",
                        "작성 제한·금지어", "새 회원", "신고·차단", "회원", "쪽지", "포인트", "로그인·계정 보안", "메일·인증", "스로틀링", "앱",
                        "보관 기간", "서버·DB", "다른 화면의 설정")
                .map(name -> ">" + name + "</h2>").toList()));
        assertThat(groups.findAll().stream().map(SiteSettingGroup::getName)).doesNotContain("AI", "출석체크", "봇 차단", "알림");
        var siteRow = html.substring(html.indexOf("data-key=\"site.title\""));
        assertThat(siteRow.substring(0, siteRow.indexOf("설정 키:"))).contains("name=\"site.title\"", ">사이트 제목</label>");
    }

    /** A site seeded before a description was reworded shows the new words (nobody can edit a description). */
    @Test
    void theScreenShowsTheDescriptionInTheCodeNotTheOneStoredLongAgo() throws Exception {
        var stored = repository.findById("site.icon").orElseThrow();
        var seededLongAgo = new SiteSetting("site.icon", stored.getSettingValue(), stored.getValueType(), "예전에 저장된 설명");
        seededLongAgo.placeIn(stored.getGroupId(), stored.getSortOrder());
        repository.saveAndFlush(seededLongAgo);
        try {
            assertThat(page()).contains("사이트 아이콘(파비콘) 파일. 비우면 기본 아이콘").doesNotContain("예전에 저장된 설명");
        } finally {
            repository.saveAndFlush(stored);
        }
    }

    @Test
    void onlyTheDeclaredSettingsAreSavedShownAndMovedAndNoneIsDeleted() throws Exception {
        var description = repository.findById("site.title").orElseThrow().getDescription();
        var title = repository.findById("site.title").orElseThrow().getSettingValue();
        try {
            assertThat(send("PUT", PATH, """
                    {"settingKey":"site.title","settingValue":"바뀐 제목","description":"바꾸려는 설명"}
                    """).statusCode()).isEqualTo(200);
            assertThat(repository.findById("site.title").orElseThrow().getDescription()).isEqualTo(description);
            assertThat(send("DELETE", PATH + "/site.title", "").statusCode()).isGreaterThanOrEqualTo(400);
            assertThat(repository.existsById("site.title")).isTrue();
        } finally {
            restoreSetting("site.title", title);
        }

        var unknown = send("PUT", PATH, """
                {"settingKey":"layout.added","settingValue":"1"}
                """);
        assertThat(unknown.statusCode()).isEqualTo(400);
        assertThat(unknown.body()).contains(com.javaboard.service.settings.SiteSettingService.UNKNOWN_SETTING);
        assertThat(repository.existsById("layout.added")).isFalse();

        // A row no code declares (a removed feature's) is left alone: not listed, not shown, not moved.
        repository.save(new SiteSetting("layout.stray", "x", "STRING", null));
        assertThat(get(PATH, "test-admin").body()).doesNotContain("layout.stray");
        assertThat(page()).doesNotContain("layout.stray");
        assertThat(send("PATCH", PATH + "/layout.stray/place", "{\"direction\":\"UP\"}").statusCode()).isEqualTo(404);
    }

    @Test
    void settingsMoveWithinTheirGroupAndBetweenGroups() throws Exception {
        Long messages = groupOf("message.page_size");
        var inMessages = keysIn(messages);
        // The group's last setting goes back last, so the group ends as it was.
        var last = inMessages.getLast();
        Long first = createGroup("배치 하나");
        Long second = createGroup("배치 둘");
        try {
            assertThat(send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":" + first + "}").statusCode())
                    .isEqualTo(204);
            assertThat(keysIn(first)).containsExactly(last);
            assertThat(send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":" + second + "}").statusCode())
                    .isEqualTo(204);
            assertThat(keysIn(second)).containsExactly(last);
            assertThat(send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":null}").statusCode()).isEqualTo(204);
            assertThat(groupOf(last)).isNull();
            assertThat(page()).contains(">미분류</h2>", "data-key=\"" + last + "\"");
        } finally {
            send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":" + messages + "}");
        }
        assertThat(keysIn(messages)).isEqualTo(inMessages);

        long audits = auditRepository.count();
        assertThat(send("PATCH", PATH + "/" + inMessages.getFirst() + "/place", "{\"direction\":\"UP\"}").statusCode())
                .isEqualTo(204);
        assertThat(auditRepository.count()).as("already first: nothing changes").isEqualTo(audits);

        // Within the group, and back.
        send("PATCH", PATH + "/message.page_size/place", "{\"direction\":\"UP\"}");
        assertThat(keysIn(messages)).containsExactly("message.daily_send_limit", "message.max_length", "message.photo_enabled",
                "message.photo_max_count", "message.page_size", "message.photo_max_mb", "message.compose_notice",
                "message.retention_months", "message.keep_limit");
        send("PATCH", PATH + "/message.page_size/place", "{\"direction\":\"DOWN\"}");
        assertThat(keysIn(messages)).isEqualTo(inMessages);
    }

    @Test
    void groupsAreMadeRenamedMovedAndDeletedWithTheirSettingsGoingToUngrouped() throws Exception {
        Long group = createGroup("배치 그룹");
        assertThat(send("POST", PATH + "/groups", "{\"name\":\"배치 그룹\"}").statusCode()).isEqualTo(409);
        assertThat(send("POST", PATH + "/groups", "{\"name\":\"  \"}").statusCode()).isEqualTo(400);
        assertThat(send("PATCH", PATH + "/groups/" + group, "{\"name\":\"사이트 기본\"}").statusCode()).isEqualTo(409);

        assertThat(send("PATCH", PATH + "/groups/" + group, "{\"name\":\"배치 새이름\"}").statusCode()).isEqualTo(204);
        assertThat(groups.findById(group).orElseThrow().getName()).isEqualTo("배치 새이름");
        var ordered = groups.findAllByOrderBySortOrderAscIdAsc();
        assertThat(ordered.getLast().getId()).as("a new group goes last").isEqualTo(group);
        send("PATCH", PATH + "/groups/" + group, "{\"direction\":\"UP\"}");
        var moved = groups.findAllByOrderBySortOrderAscIdAsc();
        assertThat(moved.get(moved.size() - 2).getId()).isEqualTo(group);

        Long messages = groupOf("message.page_size");
        var inMessages = keysIn(messages);
        var last = inMessages.getLast();
        try {
            send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":" + group + "}");
            assertThat(send("DELETE", PATH + "/groups/" + group, "").statusCode()).isEqualTo(204);
            assertThat(groups.existsById(group)).isFalse();
            assertThat(groupOf(last)).isNull();
            assertThat(repository.existsById(last)).isTrue();
            assertThat(send("DELETE", PATH + "/groups/" + group, "").statusCode()).isEqualTo(404);
        } finally {
            send("PATCH", PATH + "/" + last + "/place", "{\"groupId\":" + messages + "}");
        }
        assertThat(keysIn(messages)).isEqualTo(inMessages);
    }
}
