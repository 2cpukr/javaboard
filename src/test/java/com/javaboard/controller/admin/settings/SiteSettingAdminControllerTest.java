package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteLanguage;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.service.settings.SiteSettingService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.InetAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;

/** The site settings API and page. */
class SiteSettingAdminControllerTest extends AdminWebTestSupport {

    @Autowired
    private AdminListSettings listSettings;

    @Autowired
    private SiteSettingRegistry registry;

    @Test
    void superAdminCanReadAllDeclaredSettingsAsJson() throws Exception {
        // A row no code declares (a removed feature's) is not listed.
        repository.save(new SiteSetting("site.custom", "custom value", "STRING", "Custom setting"));

        var response = get(PATH, "test-super-admin");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(value ->
                assertThat(value).startsWith("application/json"));
        var json = JsonPath.parse(response.body());
        List<String> keys = json.read("$[*].settingKey");
        assertThat(keys).containsExactlyElementsOf(
                registry.all().stream().map(SiteSettingDefinition::key).sorted().toList());
        // A setting with fixed values carries them for the settings screen's radio buttons.
        assertThat(json.read("$[" + keys.indexOf("attendance.mode") + "].choices[*].value", java.util.List.class))
                .containsExactly("greeting", "rps");
        var definition = registry.find("attendance.mode").orElseThrow();
        assertThat(definition.defaultValue()).as("a new site starts with rock-paper-scissors").isEqualTo("rps");
        assertThat(registry.all().stream().map(SiteSettingDefinition::key).filter(key -> key.startsWith("attendance."))
                .sorted(registry.startingOrder())).as("the group's starting order").startsWith("attendance.enabled",
                "attendance.mode", "attendance.rps.phrases", "attendance.rps.min_length", "attendance.rps.max_length",
                "attendance.arrival_bonuses", "attendance.hours", "attendance.ip_once", "attendance.max_points");
        Map<String, Object> item = json.read("$[" + keys.indexOf("site.title") + "]");
        var title = repository.findById("site.title").orElseThrow();
        assertThat(item).containsOnlyKeys("settingKey", "settingValue", "valueType", "description", "updatedAt", "groupId",
                        "sortOrder", "page", "choices")
                .containsEntry("settingKey", "site.title")
                .containsEntry("settingValue", title.getSettingValue())
                .containsEntry("valueType", "STRING")
                .containsEntry("description", title.getDescription());
        assertThat(Instant.parse((String) item.get("updatedAt"))).isEqualTo(title.getUpdatedAt());
        repository.deleteById("site.custom");
    }

    @Test
    void settingsWithTheirOwnScreenAreEditedThere() throws Exception {
        var json = JsonPath.parse(get(PATH, "test-super-admin").body());
        List<String> keys = json.read("$[*].settingKey");
        assertThat((String) json.read("$[" + keys.indexOf("editor.features") + "].page")).isEqualTo("/admin/editor");
        assertThat((String) json.read("$[" + keys.indexOf("report.reasons") + "].page")).isEqualTo("/admin/reports#reasons-form");
        assertThat((Object) json.read("$[" + keys.indexOf("board.count_cache_minutes") + "].page")).isNull();

        var page = send(request(PAGE, "test-super-admin").setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).body();
        assertThat(page).contains("href=\"/admin/editor\" target=\"_blank\" rel=\"noopener\" class=\"setting-page", "href=\"/admin/reports#reasons-form\" target=\"_blank\" rel=\"noopener\" class=\"setting-page",
                        "href=\"/admin/mail\" target=\"_blank\" rel=\"noopener\" class=\"setting-page", "data-key=\"editor.features\"", "aria-label=\"신고 관리 화면에서 바꾸기\"")
                .as("in two places of their screen: one link, to the screen").containsOnlyOnce("aria-label=\"약관·방침 화면에서 바꾸기\"").contains("href=\"/admin/policies\" target")
                .doesNotContain("name=\"editor.features\"", "name=\"report.reasons\"")
                .contains("name=\"board.count_cache_minutes\"", "name=\"mail.daily_alert\"");
    }

    @Test
    void adminPageServesAssetsAndSessionCanSaveWithCsrf() throws Exception {
        String key = TEST_KEY;
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            assertThat(client.send(htmlRequest("/my/profile").build(), HttpResponse.BodyHandlers.ofString()).statusCode())
                    .isEqualTo(302);
            login(client, "test-admin");

            var page = client.send(request(PAGE, null).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(value ->
                    assertThat(value).startsWith(MediaType.TEXT_HTML_VALUE));
            assertThat(unversioned(page.body())).contains("사이트 설정 관리", "settings-ui/settings.js",
                    "<link rel=\"stylesheet\" href=\"/admin/common-ui/admin.css\">",
                    "id=\"value-site.title\" name=\"site.title\"", "설정 키: <code>site.title</code>");
            assertThat(page.body()).satisfies(inOrder("<aside class=\"sidebar ", "id=\"content\"", "id=\"settings-form\""))
                    .doesNotContain("id=\"valueType\"", "id=\"description\"", "id=\"new-setting\"", "delete-setting");

            var script = client.send(request("/admin/settings-ui/settings.js", null).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(script.statusCode()).isEqualTo(200);
            assertThat(script.body()).contains("adminApi.client", "../api/admin/settings");

            var api = request(PATH, null).build();
            assertThat(client.send(api, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);

            var put = request(PATH, null).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .PUT(HttpRequest.BodyPublishers.ofString("""
                            {"settingKey":"footer.text","settingValue":"browser"}
                            """));
            assertProblem(client.send(put.build(), HttpResponse.BodyHandlers.ofString()), 403,
                    "요청에 대한 접근이 거부되었습니다.");
            var saved = client.send(put.header("X-XSRF-TOKEN", csrfToken(cookies)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(saved.statusCode()).isEqualTo(200);

            var refreshed = client.send(api, HttpResponse.BodyHandlers.ofString());
            assertThat((List<String>) JsonPath.read(refreshed.body(), "$[?(@.settingKey == 'footer.text')].settingValue"))
                    .containsExactly("browser");
        } finally {
            restoreSetting(key, "");
        }
    }

    @Test
    void adminUpdatesASettingAndOnlyItsValueChanges() throws Exception {
        var seeded = repository.findById(TEST_KEY).orElseThrow();
        try {
            var updated = put("test-admin", """
                    {"settingKey":" FOOTER.Text ","settingValue":"회사 정보","valueType":"BOOLEAN","description":"바꾸려는 설명"}
                    """, true);
            assertThat(updated.statusCode()).isEqualTo(200);
            var updatedJson = JsonPath.parse(updated.body());
            assertThat(updatedJson.read("$.settingKey", String.class)).isEqualTo(TEST_KEY);
            assertThat(updatedJson.read("$.settingValue", String.class)).isEqualTo("회사 정보");
            assertThat(updatedJson.read("$.valueType", String.class)).isEqualTo("STRING");
            assertThat(updatedJson.read("$.description", String.class)).isEqualTo(seeded.getDescription());
            assertThat(Instant.parse(updatedJson.read("$.updatedAt", String.class))).isNotNull();
            var persisted = repository.findById(TEST_KEY).orElseThrow();
            assertThat(persisted.getSettingValue()).isEqualTo("회사 정보");
            assertThat(persisted.getValueType()).isEqualTo("STRING");
            assertThat(persisted.getDescription()).isEqualTo(seeded.getDescription());
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void aDeclaredSettingWithoutItsRowIsSavedInItsOwnersGroup() throws Exception {
        var seeded = repository.findById(TEST_KEY).orElseThrow();
        repository.delete(seeded);
        try {
            assertThat(put("test-admin", PUT_BODY, true).statusCode()).isEqualTo(200);
            var saved = repository.findById(TEST_KEY).orElseThrow();
            assertThat(saved.getSettingValue()).isEqualTo("tested");
            assertThat(saved.getDescription()).isEqualTo(seeded.getDescription());
            assertThat(saved.getGroupId()).isEqualTo(seeded.getGroupId());
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void keysNoCodeDeclaresAreRefused() throws Exception {
        var refused = put("test-admin", """
                {"settingKey":"site.put-test","settingValue":"value"}
                """, true);
        assertProblem(refused, 400, SiteSettingService.UNKNOWN_SETTING);
        assertThat(repository.existsById("site.put-test")).isFalse();
        assertThat(put("test-admin", """
                {"settingKey":".site","settingValue":"value"}
                """, true).statusCode()).isEqualTo(400);
    }

    @Test
    void knownSettingsAreValidatedAndKeepTheirOwnValueType() throws Exception {
        var pageSize = repository.findById(AdminListSettings.PAGE_SIZE_KEY).orElseThrow().getSettingValue();
        var points = repository.findById("point.enabled").orElseThrow().getSettingValue();
        try {
            for (var invalid : List.of("abc", "0", "101", "2.5", "")) {
                assertProblem(put("test-admin", """
                        {"settingKey":"admin.page_size","settingValue":"%s"}
                        """.formatted(invalid), true), 400, "목록 건수는 1~100 사이의 정수여야 합니다.");
            }
            assertProblem(put("test-admin", """
                    {"settingKey":"point.enabled","settingValue":"yes"}
                    """, true), 400, "true 또는 false만 입력할 수 있습니다.");
            assertThat(repository.findById(AdminListSettings.PAGE_SIZE_KEY).orElseThrow().getSettingValue())
                    .isEqualTo(pageSize);

            // Stored in the setting's own form and with its own type.
            var saved = put("test-admin", """
                    {"settingKey":"admin.page_size","settingValue":" 30 "}
                    """, true);
            assertThat(saved.statusCode()).isEqualTo(200);
            assertThat(JsonPath.parse(saved.body()).read("$.settingValue", String.class)).isEqualTo("30");
            assertThat(JsonPath.parse(saved.body()).read("$.valueType", String.class)).isEqualTo("NUMBER");
            assertThat(listSettings.pageSize()).isEqualTo(30);

            var bool = put("test-admin", """
                    {"settingKey":"point.enabled","settingValue":"TRUE"}
                    """, true);
            assertThat(JsonPath.parse(bool.body()).read("$.settingValue", String.class)).isEqualTo("true");
            assertThat(JsonPath.parse(bool.body()).read("$.valueType", String.class)).isEqualTo("BOOLEAN");
        } finally {
            restoreSetting(AdminListSettings.PAGE_SIZE_KEY, pageSize);
            restoreSetting("point.enabled", points);
            var types = Map.of(AdminListSettings.PAGE_SIZE_KEY, "NUMBER", "point.enabled", "BOOLEAN");
            types.forEach((key, type) -> {
                var setting = repository.findById(key).orElseThrow();
                setting.setValueType(type);
                repository.save(setting);
            });
        }
    }

    @Test
    void theServiceTimeZoneMustBeAValidZoneIdAndIsStoredNormalized() throws Exception {
        var original = repository.findById(ServiceTimeZone.KEY).map(SiteSetting::getSettingValue).orElse(null);
        try {
            for (var invalid : List.of("KST", "Mars/Olympus", " ")) {
                var refused = put("test-admin", """
                        {"settingKey":"site.time_zone","settingValue":"%s"}
                        """.formatted(invalid), true);
                assertProblem(refused, 400, "올바른 시간대가 아닙니다. 예: Asia/Seoul, UTC");
            }
            assertThat(repository.findById(ServiceTimeZone.KEY).map(SiteSetting::getSettingValue).orElse(null))
                    .isEqualTo(original);

            var saved = put("test-admin", """
                    {"settingKey":"site.time_zone","settingValue":" UTC "}
                    """, true);
            assertThat(saved.statusCode()).isEqualTo(200);
            assertThat(JsonPath.parse(saved.body()).read("$.settingValue", String.class)).isEqualTo("UTC");
            assertThat(serviceTimeZone.zone()).isEqualTo(ZoneId.of("UTC"));
        } finally {
            restoreTimeZone(original);
        }
    }

    @Test
    void thePageLanguageIsValidatedAndWrittenIntoEveryPage() throws Exception {
        var original = repository.findById(SiteLanguage.KEY).map(SiteSetting::getSettingValue).orElse(null);
        try {
            for (var invalid : List.of("ko_KR", "korean", "ko\\\"><b>", " ")) {
                var refused = put("test-admin", """
                        {"settingKey":"site.language","settingValue":"%s"}
                        """.formatted(invalid), true);
                assertProblem(refused, 400, "올바른 언어 태그가 아닙니다. 예: ko, en, en-US");
            }
            var anonymousLogin = send(htmlRequest("/login"));
            assertThat(anonymousLogin.body()).contains("<html lang=\"ko\"");

            var saved = put("test-admin", """
                    {"settingKey":"site.language","settingValue":"EN-us"}
                    """, true);
            assertThat(saved.statusCode()).isEqualTo(200);
            assertThat(JsonPath.parse(saved.body()).read("$.settingValue", String.class)).isEqualTo("en-US");

            assertThat(send(htmlRequest("/login")).body()).contains("<html lang=\"en-US\"");
            var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
            try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
                login(client, "test-admin");
                for (var page : List.of(DASHBOARD, PAGE, "/admin/audit-logs", "/admin/members", "/admin/member-groups",
                        "/admin/withdrawn-members", "/admin/users")) {
                    var html = client.send(htmlRequest(page).build(), HttpResponse.BodyHandlers.ofString());
                    assertThat(html.statusCode()).as(page).isEqualTo(200);
                    assertThat(html.body()).as(page).startsWith("<!doctype html>").contains("<html lang=\"en-US\"");
                }
            }
        } finally {
            restoreLanguage(original);
        }
    }

    @Test
    void adminCannotPutWithBlankKeyOrMissingValue() throws Exception {
        assertThat(put("test-admin", """
                {"settingKey":" ","settingValue":"value"}
                """, true).statusCode()).isEqualTo(400);
        assertThat(put("test-admin", """
                {"settingKey":"footer.text"}
                """, true).statusCode()).isEqualTo(400);
        assertThat(repository.findById(TEST_KEY).orElseThrow().getSettingValue()).isEmpty();
    }

    @Test
    void settingValueEnforcesTheLengthLimit() throws Exception {
        String key = TEST_KEY;
        String value = "x".repeat(10_000);
        String body = """
                {"settingKey":"%s","settingValue":"%s"}
                """;
        try {
            assertThat(put("test-admin", body.formatted(key, value), true).statusCode()).isEqualTo(200);

            var response = put("test-admin", body.formatted(key, value + "x"), true);
            var problem = assertProblem(response, 400, "입력한 내용을 확인해 주세요.");
            List<String> errors = problem.read("$.errors.settingValue");
            assertThat(errors).isNotEmpty();
            assertThat(repository.findById(key).orElseThrow().getSettingValue()).isEqualTo(value);
        } finally {
            restoreSetting(key, "");
        }
    }

    /** The settings screen's one save: all of it with an audit row each, or nothing with the reason for each refused. */
    @Test
    void severalValuesAreSavedTogetherOrNotAtAll() throws Exception {
        siteSettings().keep(TEST_KEY, "message.page_size", "comment.page_size");
        String body = """
                {"settings":[{"settingKey":"footer.text","settingValue":"%s"},{"settingKey":"message.page_size","settingValue":"%s"},
                 {"settingKey":"comment.page_size","settingValue":"%s"}]}""";
        int before = auditLogsFor(TEST_KEY).size();
        var refused = sendValues("test-admin", body.formatted("모두 아니면 아무것도", "4", "many"));
        assertThat(refused.statusCode()).isEqualTo(400);
        var errors = JsonPath.parse(refused.body());
        assertThat((List<String>) errors.read("$.errors['settings[1].settingValue']")).singleElement().asString().contains("5~50");
        assertThat((List<String>) errors.read("$.errors['settings[2].settingValue']")).hasSize(1);
        assertThat(repository.findById(TEST_KEY).orElseThrow().getSettingValue()).isNotEqualTo("모두 아니면 아무것도");
        assertThat(auditLogsFor(TEST_KEY)).hasSize(before);

        assertThat(sendValues("test-admin", body.formatted("모두 아니면 아무것도", "12", " 40 ")).statusCode()).isEqualTo(204);
        assertThat(repository.findById(TEST_KEY).orElseThrow().getSettingValue()).isEqualTo("모두 아니면 아무것도");
        assertThat(repository.findById("comment.page_size").orElseThrow().getSettingValue()).isEqualTo("40");
        assertThat(auditLogsFor(TEST_KEY)).hasSize(before + 1);
        assertThat(sendValues("test-admin", "{\"settings\":[]}").statusCode()).isEqualTo(400);
    }

    private HttpResponse<String> sendValues(String username, String body) throws Exception {
        return sendJson("PUT", PATH + "/values", username, "test-password", body);
    }

    @Test
    void successfulPutsAuditTheAuthenticatedActorAndRequestMetadata() throws Exception {
        String key = TEST_KEY;
        String body = """
                {"settingKey":" FOOTER.Text ","settingValue":"%s"}
                """;
        try {
            assertThat(put("test-admin", body.formatted("first-setting-value"), true).statusCode()).isEqualTo(200);
            assertThat(put("test-admin", body.formatted("second-setting-value"), true).statusCode()).isEqualTo(200);

            var logs = auditLogsFor(key);
            assertThat(logs).hasSize(2).allSatisfy(log -> {
                assertThat(log.getAction()).isEqualTo("SITE_SETTING_UPDATE");
                assertThat(log.getHttpMethod()).isEqualTo("PUT");
                assertThat(log.getPath()).isEqualTo(PATH);
                assertThat(log.getTargetType()).isEqualTo("SITE_SETTING");
                assertThat(log.getTargetId()).isEqualTo(key);
                assertThat(log.getIpAddress()).isNotBlank();
                var address = InetAddress.getByName(log.getIpAddress());
                assertThat(address.isLoopbackAddress()).isTrue();
                assertThat(address).as("audit IP is recorded as IPv4").isInstanceOf(java.net.Inet4Address.class);
                assertThat(log.getIpAddress()).isEqualTo("127.0.0.1");
                assertThat(log.getUserAgent()).isEqualTo("Javaboard-Integration-Test");
                assertThat(log.getDetail()).isEqualTo("username=test-admin");
                assertThat(log.getUser().getId()).isEqualTo(admin.getUser().getId());
                assertThat(log.getAdminUser().getId()).isEqualTo(admin.getId());
                assertThat(log.getCreatedAt()).isNotNull();
            });
        } finally {
            restoreSetting(key, "");
        }
    }

    @Test
    void validationFailureReturnsMessagesByField() throws Exception {
        var response = put("test-admin", """
                {"settingKey":" "}
                """, true);

        var problem = assertProblem(response, 400, "입력한 내용을 확인해 주세요.");
        Map<String, List<String>> errors = problem.read("$.errors");
        assertThat(errors).containsOnlyKeys("settingKey", "settingValue");
        assertThat(errors.get("settingKey")).isNotEmpty().allSatisfy(message -> assertThat(message).isNotBlank());
        assertThat(errors.get("settingValue")).isNotEmpty().allSatisfy(message -> assertThat(message).isNotBlank());
    }

    @Test
    void malformedJsonReturnsBadRequestProblem() throws Exception {
        var response = put("test-admin", "{\"settingKey\":", true);

        assertProblem(response, 400, "잘못된 요청 본문 형식입니다.");
    }

    @Test
    void unsupportedContentTypeReturnsProblemAndSupportedType() throws Exception {
        var response = put("test-admin", PUT_BODY, true, MediaType.TEXT_PLAIN_VALUE);

        assertProblem(response, 415, "지원하지 않는 Content-Type입니다.");
        assertThat(response.headers().firstValue("Accept")).contains(MediaType.APPLICATION_JSON_VALUE);
    }

    @Test
    void unmappedPathReturnsNotFoundProblem() throws Exception {
        String path = "/api/admin/not-mapped";
        assertProblemAt(get(path, "test-admin"), 404, path);
    }

    @Test
    void unsupportedMethodReturnsProblemAndAllowedMethods() throws Exception {
        var post = request(PATH, "test-admin").POST(HttpRequest.BodyPublishers.noBody());
        addCsrf(post, "test-admin");
        var response = send(post);

        assertProblemAt(response, 405, PATH);
        assertThat(response.headers().firstValue("Allow")).hasValueSatisfying(value ->
                assertThat(value).contains("GET", "PUT"));
    }

    @Test
    void unsupportedAcceptTypeReturnsNotAcceptableProblem() throws Exception {
        var request = request(PATH, "test-admin").setHeader("Accept", MediaType.APPLICATION_XML_VALUE);

        assertProblemAt(send(request), 406, PATH);
    }
}
