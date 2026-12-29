package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.security.AccessBlock;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.repository.security.AccessBlockRepository;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The settings file: what was chosen is in it, an uploaded one shows what differs, and all of that is applied or nothing. */
class SettingsFileTest extends AdminWebTestSupport {

    private static final String FILE = "/api/admin/settings-file";
    private static final String SUPER = "test-super-admin";
    private static final String DOWNLOADED = "SITE_SETTING_FILE_DOWNLOAD";

    @Autowired
    private SiteSettingRegistry registry;

    @Autowired
    private SiteSettingGroupRepository groups;

    @Autowired
    private AdminMenuPositionRepository menus;

    @Autowired
    private AccessBlockRepository blocks;

    @Test
    void theFileHoldsWhatWasChosenAndNeverSecretsOrPolicyTexts() throws Exception {
        restoreSetting("turnstile.secret_key", "file-test-secret");
        long before = downloads();
        try {
            var response = get(FILE + "?" + everyGroup(), SUPER);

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
            assertThat((Map<?, ?>) JsonPath.read(response.body(), "$.parts")).as("only what was chosen").isEmpty();
            assertThat(downloads()).as("who took them is recorded").isEqualTo(before + 1);

            var one = repository.findById("message.daily_send_limit").orElseThrow().getGroupId();
            var some = get(FILE + "?group=" + one + "&part=settingGroups&part=adminMenus&part=ipBlocks", SUPER);
            assertThat((Map<String, String>) JsonPath.read(some.body(), "$.settings")).containsKey("message.daily_send_limit")
                    .doesNotContainKey("site.title");
            assertThat((Map<String, ?>) JsonPath.read(some.body(), "$.parts")).containsOnlyKeys("settingGroups", "adminMenus", "ipBlocks");
            assertThat(get(FILE, SUPER).statusCode()).as("nothing chosen").isEqualTo(400);
        } finally {
            restoreSetting("turnstile.secret_key", "");
        }
    }

    @Test
    void theSiteItselfHasNothingToChange() throws Exception {
        var file = get(FILE + "?" + everyGroup() + "&part=settingGroups&part=adminMenus&part=boards&part=emailDomainBlocks&part=ipBlocks", SUPER);
        var same = compare(file.body());
        assertThat(same.read("$.changes", List.class)).isEmpty();
        assertThat(same.read("$.refused", List.class)).isEmpty();
        assertThat(same.read("$.parts[*].lines[*]", List.class)).isEmpty();
    }

    @Test
    void comparingShowsWhatWouldChangeAndWhatCannot() throws Exception {
        restoreSetting(TEST_KEY, "now");
        try {
            var json = compare("""
                    {"format":"javaboard-site-settings","savedAt":"2026-12-20T00:12:00Z","settings":{
                     "footer.text":"before","admin.page_size":"many","site.icon":"gone.png","no.such":"1",
                     "policy.terms":"old terms","turnstile.secret_key":"x","seo.robots_txt":null,
                     "site.title":"bad\\u0000title"}}""");

            assertThat(json.read("$.savedAt", String.class)).matches("2026-12-\\d\\d \\d\\d:12");
            assertThat(json.read("$.changes[*].key", List.class)).containsExactly(TEST_KEY);
            assertThat(json.read("$.changes[0].now", String.class)).isEqualTo("now");
            assertThat(json.read("$.changes[0].value", String.class)).isEqualTo("before");
            assertThat(json.read("$.refused[*].key", List.class)).containsExactly("admin.page_size", "no.such",
                    "policy.terms", "seo.robots_txt", "site.icon", "site.title", "turnstile.secret_key");
            assertThat(json.read("$.refused[1].reason", String.class)).isEqualTo("이 사이트에 없는 설정입니다.");
            assertThat(value(TEST_KEY)).as("nothing is changed yet").isEqualTo("now");

            assertThat(send("POST", FILE + "/compare", "{\"file\":{\"settings\":{\"footer.text\":\"x\"}}}", SUPER).body())
                    .contains("내려받은 파일이 아닙니다.");
            assertThat(send("POST", FILE + "/compare", "{\"file\":" + parts("\"settingGroups\":{\"groups\":[{\"name\":\"\",\"items\":[]}],\"ungrouped\":[]}")
                    + "}", SUPER).body()).contains("읽을 수 없습니다");
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void allIsAppliedOnlyWhileTheSiteIsAsItWasShown() throws Exception {
        restoreSetting(TEST_KEY, "now");
        try {
            var file = "{\"format\":\"javaboard-site-settings\",\"settings\":{\"footer.text\":\"before\"}}";
            var seen = compare(file).read("$.seen", String.class);
            restoreSetting(TEST_KEY, "meanwhile");
            assertThat(apply(file, seen).statusCode()).isEqualTo(409);
            assertThat(value(TEST_KEY)).isEqualTo("meanwhile");

            var applied = apply(file, compare(file).read("$.seen", String.class));
            assertThat(applied.statusCode()).as(applied.body()).isEqualTo(204);
            assertThat(value(TEST_KEY)).isEqualTo("before");
            assertThat(auditLogsFor(TEST_KEY)).extracting("action").contains("SITE_SETTING_UPDATE");
        } finally {
            restoreSetting(TEST_KEY, "");
        }
    }

    @Test
    void groupsAndMenusAreArrangedAsInTheFileAndBack() throws Exception {
        var now = JsonPath.parse(get(FILE + "?part=settingGroups&part=adminMenus", SUPER).body()).read("$.parts", Map.class);
        var original = JsonPath.parse(Map.of("format", "javaboard-site-settings", "parts", now)).jsonString();
        var changed = JsonPath.parse(original);
        List<Map<String, Object>> settingGroups = changed.read("$.parts.settingGroups.groups");
        var last = settingGroups.removeLast();
        settingGroups.addFirst(last);
        settingGroups.add(Map.of("name", "파일 그룹", "items", List.of(TEST_KEY, "no.such")));
        settingGroups.subList(0, settingGroups.size() - 1).forEach(group -> ((List<?>) group.get("items")).remove(TEST_KEY));
        List<String> hidden = changed.read("$.parts.adminMenus.hidden");
        hidden.add("editor");
        try {
            var shown = compare(changed.jsonString());
            assertThat(shown.read("$.parts[0].lines[*].value", List.class)).contains("파일 그룹", "1번째");
            assertThat(shown.read("$.parts[0].title", String.class)).isEqualTo("사이트 설정의 그룹 이름과 순서 3곳");
            assertThat(shown.read("$.parts[1].lines[*].value", List.class)).containsExactly("숨김");

            var applied = apply(changed.jsonString(), shown.read("$.seen", String.class));
            assertThat(applied.statusCode()).as(applied.body()).isEqualTo(204);
            assertThat(groups.findAllByOrderBySortOrderAscIdAsc()).extracting(group -> group.getName())
                    .startsWith((String) last.get("name")).endsWith("파일 그룹");
            assertThat(menus.findHiddenKeys()).contains("editor");
            assertThat(auditRepository.findAll()).extracting("action").contains("SITE_SETTING_ARRANGE", "ADMIN_MENU_ARRANGE");
            assertThat(compare(changed.jsonString()).read("$.parts", List.class)).as("so already").isEmpty();
        } finally {
            var back = apply(original, compare(original).read("$.seen", String.class));
            assertThat(back.statusCode()).as(back.body()).isEqualTo(204);
        }
        var restored = JsonPath.parse(get(FILE + "?part=settingGroups&part=adminMenus", SUPER).body()).read("$.parts", Map.class);
        assertThat(restored).isEqualTo(now);
    }

    @Test
    void blocksAreOnlyAddedAndNeverShutOutTheAdministrator() throws Exception {
        var kept = blocks.save(new AccessBlock(AccessBlock.TYPE_IP, "198.51.100.7/32", "그대로", null));
        try {
            var file = parts("""
                    "ipBlocks":{"blocks":[{"value":"198.51.100.7","reason":"파일의 이유"},{"value":"198.51.100.0/28","reason":"봇"},
                     {"value":"127.0.0.0/8"},{"value":"nothing"},{"value":"198.51.100.9","until":"2020-01-01T00:00:00Z"}]},
                    "emailDomainBlocks":{"blocks":[{"value":"file-test.example","until":"2099-01-01T00:00:00Z"}]}""");
            var shown = compare(file);
            assertThat(shown.read("$.parts[*].title", List.class)).containsExactly("이메일 도메인 차단 1개 더하기", "IP 차단 1개 더하기");
            assertThat(shown.read("$.refused[*].key", List.class)).containsExactly("127.0.0.0/8", "nothing");
            assertThat(shown.read("$.refused[0].reason", String.class)).contains("내 IP(127.0.0.1)");

            assertThat(apply(file, shown.read("$.seen", String.class)).statusCode()).isEqualTo(204);
            assertThat(blocks.findByBlockTypeAndBlockValue(AccessBlock.TYPE_IP, "198.51.100.0/28")).get()
                    .extracting(AccessBlock::getReason).isEqualTo("봇");
            assertThat(blocks.findById(kept.getId())).get().extracting(AccessBlock::getReason).isEqualTo("그대로");
            assertThat(blocks.findByBlockTypeAndBlockValue(AccessBlock.TYPE_EMAIL_DOMAIN, "file-test.example")).get()
                    .extracting(AccessBlock::getExpiresAt).isEqualTo(Instant.parse("2099-01-01T00:00:00Z"));
            assertThat(blocks.findByBlockTypeAndBlockValue(AccessBlock.TYPE_IP, "198.51.100.9/32")).isEmpty();
        } finally {
            blocks.deleteAll(blocks.findAll().stream().filter(block -> block.getBlockValue().startsWith("198.51.100.")
                    || block.getBlockValue().equals("file-test.example")).toList());
        }
    }

    @Test
    void onlySuperAdministratorsHaveTheFile() throws Exception {
        long before = downloads();
        assertThat(get(FILE + "?" + everyGroup(), "test-admin").statusCode()).isEqualTo(403);
        assertThat(send("POST", FILE + "/compare", "{}", "test-admin").statusCode()).isEqualTo(403);
        assertThat(send("PUT", FILE, "{}", "test-admin").statusCode()).isEqualTo(403);
        assertThat(downloads()).isEqualTo(before);
        var page = send(request("/admin/settings-file", SUPER).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).body();
        assertThat(page).contains("id=\"settings-download\"", "value=\"ipBlocks\"", "사이트 제목이 든 그룹(사이트 기본)");
        assertThat(page).doesNotContainPattern("value=\"ipBlocks\"[^>]*checked");
        assertThat(page).containsPattern("value=\"boards\"[^>]*checked");
    }

    private String everyGroup() {
        return "group=0&" + groups.findAll().stream().map(group -> "group=" + group.getId()).collect(Collectors.joining("&"));
    }

    private static String parts(String parts) {
        return "{\"format\":\"javaboard-site-settings\",\"parts\":{" + parts + "}}";
    }

    private DocumentContext compare(String file) throws Exception {
        var response = send("POST", FILE + "/compare", "{\"file\":" + file + "}", SUPER);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.parse(response.body());
    }

    private HttpResponse<String> apply(String file, String seen) throws Exception {
        return send("PUT", FILE, "{\"file\":" + file + ",\"seen\":\"" + seen + "\"}", SUPER);
    }

    private String value(String key) {
        return repository.findById(key).orElseThrow().getSettingValue();
    }

    private long downloads() {
        return auditRepository.findAll().stream().filter(log -> DOWNLOADED.equals(log.getAction())).count();
    }

    private HttpResponse<String> send(String method, String path, String body, String username) throws Exception {
        var request = request(path, username).header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        addCsrf(request, username);
        return send(request);
    }
}
