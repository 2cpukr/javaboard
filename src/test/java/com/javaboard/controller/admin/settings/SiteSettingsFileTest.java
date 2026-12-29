package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The site settings as a file: what is in it, what an uploaded one would change, and changing only what was picked. */
class SiteSettingsFileTest extends AdminWebTestSupport {

    private static final String FILE = PATH + "/file";
    private static final String SUPER = "test-super-admin";
    private static final String DOWNLOADED = "SITE_SETTING_FILE_DOWNLOAD";

    @Autowired
    private SiteSettingRegistry registry;

    @Test
    void theFileHoldsEverySettingButSecretsPolicyTextsAndRestrictions() throws Exception {
        restoreSetting("turnstile.secret_key", "file-test-secret");
        long before = downloads();
        try {
            var response = get(FILE, SUPER);

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue(HttpHeaders.CONTENT_DISPOSITION).orElseThrow())
                    .matches("attachment; filename=\"site-settings-\\d{4}-\\d\\d-\\d\\d\\.json\"");
            assertThat(response.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElseThrow()).contains("no-store");
            assertThat(response.body()).doesNotContain("file-test-secret");
            Map<String, String> settings = JsonPath.read(response.body(), "$.settings");
            var leftOut = registry.all().stream().map(SiteSettingDefinition::key).filter(key -> !settings.containsKey(key)).toList();
            assertThat(leftOut).containsExactlyInAnyOrder("turnstile.secret_key", "policy.terms", "policy.privacy",
                    "policy.email_refusal", "policy.collection", "policy.marketing", "policy.third_party", "policy.inquiry",
                    "restriction.signup_closed", "restriction.read_only", "restriction.member_sign_in_closed", "restriction.notice",
                    "restriction.ends_at", "restriction.opens_itself");
            assertThat(settings).containsKeys("policy.marketing.enabled", "mail.host", "site.title");
            assertThat(downloads()).as("who took them is recorded").isEqualTo(before + 1);

            var same = send("POST", FILE + "/compare", response.body(), SUPER);
            assertThat(same.statusCode()).as(same.body()).isEqualTo(200);
            assertThat((List<?>) JsonPath.read(same.body(), "$.changes")).isEmpty();
            assertThat((List<?>) JsonPath.read(same.body(), "$.refused")).isEmpty();
        } finally {
            restoreSetting("turnstile.secret_key", "");
        }
    }

    @Test
    void comparingShowsWhatWouldChangeAndWhatCannot() throws Exception {
        restoreSetting(TEST_KEY, "now");
        try {
            var response = send("POST", FILE + "/compare", """
                    {"format":"javaboard-site-settings","savedAt":"2026-12-20T00:12:00Z","settings":{
                     "footer.text":"before","admin.page_size":"many","site.icon":"gone.png","no.such":"1",
                     "policy.terms":"old terms","turnstile.secret_key":"x","seo.robots_txt":null,
                     "site.title":"bad\\u0000title"}}""", SUPER);

            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            var json = JsonPath.parse(response.body());
            assertThat(json.read("$.savedAt", String.class)).matches("2026-12-\\d\\d \\d\\d:12");
            assertThat(json.read("$.changes[*].key", List.class)).containsExactly(TEST_KEY);
            assertThat(json.read("$.changes[0].now", String.class)).isEqualTo("now");
            assertThat(json.read("$.changes[0].value", String.class)).isEqualTo("before");
            assertThat(json.read("$.refused[*].key", List.class)).containsExactly("admin.page_size", "no.such",
                    "policy.terms", "seo.robots_txt", "site.icon", "site.title", "turnstile.secret_key");
            assertThat(json.read("$.refused[1].reason", String.class)).isEqualTo("이 사이트에 없는 설정입니다.");
            assertThat(value(TEST_KEY)).as("nothing is changed yet").isEqualTo("now");

            assertThat(send("POST", FILE + "/compare", "{\"settings\":{\"footer.text\":\"x\"}}", SUPER).body())
                    .contains("사이트 설정에서 내려받은 파일이 아닙니다.");
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void pickedSettingsAreChangedTogetherOrNotAtAll() throws Exception {
        var size = value("admin.page_size");
        restoreSetting(TEST_KEY, "now");
        try {
            var refused = send("PUT", FILE, items(item(TEST_KEY, "before", "now"), item("admin.page_size", "many", size)), SUPER);
            assertThat(refused.statusCode()).isEqualTo(400);
            assertThat(refused.body()).contains("admin.page_size: ");
            assertThat(value(TEST_KEY)).as("the one before it went back").isEqualTo("now");

            var meanwhile = send("PUT", FILE, items(item(TEST_KEY, "before", "earlier")), SUPER);
            assertThat(meanwhile.statusCode()).isEqualTo(409);
            assertThat(value(TEST_KEY)).isEqualTo("now");

            var policy = send("PUT", FILE, items(item("policy.terms", "old", value("policy.terms"))), SUPER);
            assertThat(policy.statusCode()).isEqualTo(400);

            var saved = send("PUT", FILE, items(item(TEST_KEY, "before", "now")), SUPER);
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
            assertThat(value(TEST_KEY)).isEqualTo("before");
            assertThat(auditLogsFor(TEST_KEY)).extracting("action").containsExactly("SITE_SETTING_UPDATE");
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void onlySuperAdministratorsHaveTheFile() throws Exception {
        long before = downloads();
        assertThat(get(FILE, "test-admin").statusCode()).isEqualTo(403);
        assertThat(send("POST", FILE + "/compare", "{}", "test-admin").statusCode()).isEqualTo(403);
        assertThat(send("PUT", FILE, items(item(TEST_KEY, "x", "")), "test-admin").statusCode()).isEqualTo(403);
        assertThat(downloads()).isEqualTo(before);
        assertThat(page("test-admin")).doesNotContain("settings-download", "settings-file");
        assertThat(page(SUPER)).contains("id=\"settings-download\"", "id=\"settings-upload\"", "id=\"settings-file-dialog\"");
    }

    private String page(String username) throws Exception {
        return send(request(PAGE, username).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).body();
    }

    private String value(String key) {
        return repository.findById(key).orElseThrow().getSettingValue();
    }

    private long downloads() {
        return auditRepository.findAll().stream().filter(log -> DOWNLOADED.equals(log.getAction())).count();
    }

    private static String item(String key, String value, String now) {
        return "{\"key\":\"%s\",\"value\":\"%s\",\"now\":\"%s\"}".formatted(key, value, now);
    }

    private static String items(String... items) {
        return "{\"settings\":[" + String.join(",", items) + "]}";
    }

    private HttpResponse<String> send(String method, String path, String body, String username) throws Exception {
        var request = request(path, username).header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        addCsrf(request, username);
        return send(request);
    }
}
