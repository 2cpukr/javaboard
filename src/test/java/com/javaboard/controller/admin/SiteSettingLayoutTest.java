package com.javaboard.controller.admin;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings screen arranged in groups: system settings start in their owners' groups, may be moved and changed
 * (value only) but never deleted; settings administrators added may also be deleted. Groups are made, renamed, moved
 * and deleted (their settings go to 미분류). Keys start with "layout." and groups with "배치" (contexts are shared).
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

    private String page() throws IOException, InterruptedException {
        var response = send(request(PAGE, "test-admin").setHeader("Accept", "text/html"));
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
        assertThat(groupName("message.page_size")).isEqualTo("쪽지·알림");
        assertThat(groupName("site.title")).isEqualTo("사이트 기본");
        assertThat(groupName("app.rate_limits")).isEqualTo("요청 한도");
        assertThat(groupName("mcp.guest_rate_limits")).isEqualTo("요청 한도");
        assertThat(groupName("security.failure_cooldown_minutes")).isEqualTo("요청 한도");
        assertThat(groupName("agent_stats.retention_days")).isEqualTo("로그 보관");
        assertThat(groupName("word_filter.nickname")).isEqualTo("작성 제한·금지어");
        assertThat(keysIn(groupOf("message.page_size"))).containsExactly("member.unread_sync_hours",
                "message.compose_notice", "message.daily_send_limit", "message.keep_limit", "message.max_length",
                "message.page_size", "message.retention_months", "notification.retention_days");

        var html = page();
        assertThat(html).satisfies(inOrder("class=\"group-name ", ">사이트 기본</h2>", "data-key=\"site.description\"",
                "data-key=\"site.title\""));
        // The starting groups come by what an administrator looks for (SettingGroups.ORDER).
        assertThat(html).satisfies(inOrder(com.javaboard.service.settings.SettingGroups.ORDER.stream()
                .map(name -> ">" + name + "</h2>").toList()));
        var siteRow = html.substring(html.indexOf("data-key=\"site.title\""));
        assertThat(siteRow.substring(0, siteRow.indexOf("</tr>"))).contains("class=\"edit-setting ")
                .doesNotContain("class=\"delete-setting ");
    }

    @Test
    void systemSettingsKeepTheirDescriptionAndAreNeverDeletedButAddedOnesAre() throws Exception {
        var description = repository.findById("site.title").orElseThrow().getDescription();
        var title = repository.findById("site.title").orElseThrow().getSettingValue();
        try {
            assertThat(send("PUT", PATH, """
                    {"settingKey":"site.title","settingValue":"바뀐 제목","valueType":"STRING","description":"바꾸려는 설명"}
                    """).statusCode()).isEqualTo(200);
            assertThat(repository.findById("site.title").orElseThrow().getDescription()).isEqualTo(description);
            var refused = send("DELETE", PATH + "/site.title", "");
            assertThat(refused.statusCode()).isEqualTo(400);
            assertThat(refused.body()).contains("시스템 설정은 삭제할 수 없습니다.");
            assertThat(repository.existsById("site.title")).isTrue();
        } finally {
            restoreSetting("site.title", title);
        }

        Long group = createGroup("배치 추가");
        var created = send("PUT", PATH, """
                {"settingKey":"layout.added","settingValue":"1","valueType":"NUMBER","description":"추가","groupId":%d}
                """.formatted(group));
        assertThat(created.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(created.body()).read("$.system", Boolean.class)).isFalse();
        assertThat(groupOf("layout.added")).isEqualTo(group);
        assertThat(row(page(), "layout.added")).contains("class=\"delete-setting ");

        assertThat(send("DELETE", PATH + "/layout.added", "").statusCode()).isEqualTo(204);
        assertThat(repository.existsById("layout.added")).isFalse();
        assertThat(auditLogsFor("layout.added")).extracting(log -> log.getAction())
                .contains("SITE_SETTING_UPDATE", "SITE_SETTING_DELETE");
        assertThat(send("DELETE", PATH + "/layout.added", "").statusCode()).isEqualTo(404);
        assertThat(send("PUT", PATH, """
                {"settingKey":"layout.nogroup","settingValue":"","valueType":"STRING","groupId":999999}
                """).statusCode()).isEqualTo(400);
    }

    @Test
    void settingsMoveWithinTheirGroupAndBetweenGroups() throws Exception {
        Long first = createGroup("배치 하나");
        Long second = createGroup("배치 둘");
        for (var key : List.of("layout.a", "layout.b", "layout.c")) {
            send("PUT", PATH, """
                    {"settingKey":"%s","settingValue":"","valueType":"STRING","groupId":%d}
                    """.formatted(key, first));
        }
        assertThat(keysIn(first)).containsExactly("layout.a", "layout.b", "layout.c");

        assertThat(send("PATCH", PATH + "/layout.c/place", "{\"direction\":\"UP\"}").statusCode()).isEqualTo(204);
        assertThat(keysIn(first)).containsExactly("layout.a", "layout.c", "layout.b");
        long audits = auditRepository.count();
        assertThat(send("PATCH", PATH + "/layout.a/place", "{\"direction\":\"UP\"}").statusCode()).isEqualTo(204);
        assertThat(auditRepository.count()).as("already first: nothing changes").isEqualTo(audits);

        assertThat(send("PATCH", PATH + "/layout.a/place", "{\"groupId\":" + second + "}").statusCode()).isEqualTo(204);
        assertThat(keysIn(second)).containsExactly("layout.a");
        assertThat(send("PATCH", PATH + "/layout.a/place", "{\"groupId\":null}").statusCode()).isEqualTo(204);
        assertThat(groupOf("layout.a")).isNull();
        assertThat(page()).contains(">미분류</h2>", "data-key=\"layout.a\"");

        // A system setting moves too, and back.
        Long messages = groupOf("message.page_size");
        send("PATCH", PATH + "/message.page_size/place", "{\"direction\":\"UP\"}");
        assertThat(keysIn(messages)).containsExactly("member.unread_sync_hours", "message.compose_notice",
                "message.daily_send_limit", "message.keep_limit", "message.page_size", "message.max_length",
                "message.retention_months", "notification.retention_days");
        send("PATCH", PATH + "/message.page_size/place", "{\"direction\":\"DOWN\"}");
        assertThat(keysIn(messages)).containsExactly("member.unread_sync_hours", "message.compose_notice",
                "message.daily_send_limit", "message.keep_limit", "message.max_length", "message.page_size",
                "message.retention_months", "notification.retention_days");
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

        send("PUT", PATH, """
                {"settingKey":"layout.grouped","settingValue":"","valueType":"STRING","groupId":%d}
                """.formatted(group));
        assertThat(send("DELETE", PATH + "/groups/" + group, "").statusCode()).isEqualTo(204);
        assertThat(groups.existsById(group)).isFalse();
        assertThat(groupOf("layout.grouped")).isNull();
        assertThat(repository.existsById("layout.grouped")).isTrue();
        assertThat(send("DELETE", PATH + "/groups/" + group, "").statusCode()).isEqualTo(404);
    }

    private static String row(String html, String key) {
        var start = html.indexOf("data-key=\"" + key + "\"");
        assertThat(start).as(key).isNotNegative();
        return html.substring(start, html.indexOf("</tr>", start));
    }
}
