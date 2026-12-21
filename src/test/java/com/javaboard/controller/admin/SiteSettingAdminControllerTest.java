package com.javaboard.controller.admin;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteLanguage;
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

    @Test
    void adminCanReadAllDeclaredSettingsAsJson() throws Exception {
        // A row no code declares (a removed feature's) is not listed.
        repository.save(new SiteSetting("site.custom", "custom value", "STRING", "Custom setting"));

        var response = get(PATH, "test-admin");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(value ->
                assertThat(value).startsWith("application/json"));
        var json = JsonPath.parse(response.body());
        List<String> keys = json.read("$[*].settingKey");
<<<<<<< HEAD
        assertThat(keys).containsExactly("admin.page_size", "agent_stats.retention_days", "alert.db_pool_wait_seconds", "alert.disk_min_free_percent", "alert.rate_limit_repeat_minutes", "alert.rate_limit_rules", "analytics.member_titles", "analytics.public_titles", "analytics.script", "app.access_token_minutes", "app.android_latest_version", "app.android_min_version", "app.android_store_url", "app.home_boards", "app.home_posts", "app.ios_latest_version", "app.ios_min_version", "app.ios_store_url", "app.login_keep_days", "app.maintenance", "app.maintenance_message", "app.rate_block_minutes", "app.rate_limits", "app.sign_in_callback", "app.write_rate_limits", "article.max_content_length", "article.min_content_length", "article.min_title_length", "attachment.daily_download_count", "attachment.daily_download_mb", "attachment.daily_upload_count", "attachment.daily_upload_mb", "attachment.max_file_mb", "attachment.max_request_mb", "attachment.thumbnail_concurrency", "attendance.arrival_bonuses", "attendance.enabled", "attendance.greeting_length", "attendance.hours", "attendance.ip_once", "attendance.max_points", "attendance.min_points", "attendance.mode", "attendance.multiplier", "attendance.page_size", "attendance.rps.draw_bonus", "attendance.rps.draw_points", "attendance.rps.lose_bonus", "attendance.rps.lose_points", "attendance.rps.max_length", "attendance.rps.min_length", "attendance.rps.phrases", "attendance.rps.win_bonus", "attendance.rps.win_points", "attendance.streak_bonus", "attendance.streak_days", "banner.stats_flush_seconds", "block.enabled", "block.max_blocks", "block.member_days", "block.min_level", "block.min_points", "block.period_days", "block.period_limit", "block.points", "board.copy_move_comment", "board.count_cache_minutes", "board.edited_mark_days", "board.inquiry_lookup_failures", "board.inquiry_lookup_lock_minutes", "bot_block.block_empty", "bot_block.user_agents", "comment.max_length", "comment.max_replies", "comment.min_length", "comment.order", "comment.page_size", "db.lock_timeout_seconds", "db.slow_query_seconds", "db.statement_timeout_seconds", "editor.features", "footer.links", "footer.text", "footer.top", "giveaway.loser_fee_percent", "giveaway.max_cost_points", "home.cache_minutes", "home.left", "home.right", "image.hotlink_allowed_hosts", "image.hotlink_block", "log.access_retention_months", "log.admin_retention_months", "log.attendance_retention_months", "log.audit_retention_months", "log.download_retention_months", "log.error_retention_months", "log.mcp_usage_retention_months", "log.point_retention_months", "log.rate_limit_retention_months", "log.search_retention_months", "log.search_stats_retention_months", "log.slow_query_retention_months", "login.failure_window_minutes", "login.keep_days", "login.keep_enabled", "login.lock_minutes", "login.max_failures_per_account", "login.max_failures_per_account_ip", "login.max_failures_per_ip", "login.password_reveal", "mail.daily_limit", "mail.find_username_body", "mail.find_username_subject", "mail.from", "mail.host", "mail.password_reset_body", "mail.password_reset_subject", "mail.port", "mail.reauth_body", "mail.reauth_subject", "mail.security", "mail.site_url", "mail.username", "mail.verification_body", "mail.verification_subject", "marketing.channels", "marketing.consent_notice_body", "marketing.consent_notice_subject", "marketing.footer", "mcp.allowed_app_hosts", "mcp.comment_max", "mcp.content_max_chars", "mcp.guest_enabled", "mcp.guest_rate_limits", "mcp.member_enabled", "mcp.member_rate_limits", "mcp.rate_block_minutes", "member.bio_enabled", "member.bio_max_length", "member.email_verification", "member.email_verification_hours", "member.icon_enabled", "member.icon_height", "member.icon_max_kb", "member.icon_max_width", "member.nickname_change_wait", "member.nickname_max_length", "member.purge_after_days", "member.show_level", "member.signature_enabled", "member.signature_max_length", "member.signup_limits", "member.unread_sync_hours", "member.unverified_purge_days", "message.compose_notice", "message.daily_send_limit", "message.keep_limit", "message.max_length", "message.page_size", "message.retention_months", "minigame.comment_bot.boards", "minigame.comment_bot.daily", "minigame.comment_bot.enabled", "minigame.comment_bot.max_points", "minigame.comment_bot.member", "minigame.comment_bot.message", "minigame.comment_bot.min_points", "minigame.comment_bot.percent", "minigame.snail.daily_plays", "minigame.snail.enabled", "minigame.snail.first_times", "minigame.snail.max_bet", "minigame.snail.min_bet", "minigame.snail.second_times", "minigame.snail.snails", "minigame.snail.third_points", "notification.retention_days", "point.comment_article_days", "point.enabled", "point.expire_days", "point.gift_enabled", "point.gift_fee_percent", "point.gift_limit_count", "point.gift_limit_days", "point.gift_max", "point.gift_min", "point.gift_min_level", "point.login", "point.message_daily_limit", "point.message_send", "policy.collection", "policy.email_refusal", "policy.inquiry", "policy.marketing", "policy.marketing.enabled", "policy.privacy", "policy.terms", "policy.third_party", "policy.third_party.enabled", "posting.article_limits", "posting.article_new_member_limits", "posting.article_visitor_limits", "posting.article_visitor_total_limits", "posting.article_wait", "posting.comment_limits", "posting.comment_new_member_limits", "posting.comment_visitor_limits", "posting.comment_visitor_total_limits", "posting.comment_wait", "posting.message_wait", "posting.new_member_days", "posting.new_member_message_daily_limit", "presence.window_minutes", "ranking.size", "report.daily_limit", "report.false_days", "report.false_limit", "report.member_days", "report.messages", "report.min_points", "report.reasons", "report.reported_days", "report.same_member_days", "search.bigram_enabled", "search.count_limit", "search.popular_size", "security.admin_otp_required", "security.failure_cooldown_minutes", "security.rate_limit_alert_minutes", "seo.robots_txt", "site.description", "site.icon",
                "site.language", "site.menu", "site.theme", "site.time_zone", "site.title", "social.apple.enabled", "social.google.enabled",
=======
        assertThat(keys).containsExactly("admin.page_size", "agent_stats.retention_days", "alert.db_pool_wait_seconds", "alert.disk_min_free_percent", "alert.rate_limit_repeat_minutes", "alert.rate_limit_rules", "analytics.member_titles", "analytics.public_titles", "analytics.script", "app.access_token_minutes", "app.android_store_url", "app.home_boards", "app.home_posts", "app.ios_store_url", "app.latest_version", "app.login_keep_days", "app.maintenance", "app.maintenance_message", "app.min_version", "app.rate_block_minutes", "app.rate_limits", "app.sign_in_callback", "app.write_rate_limits", "article.max_content_length", "article.min_content_length", "article.min_title_length", "attachment.daily_download_count", "attachment.daily_download_mb", "attachment.daily_upload_count", "attachment.daily_upload_mb", "attachment.max_file_mb", "attachment.max_request_mb", "attachment.thumbnail_concurrency", "attendance.arrival_bonuses", "attendance.enabled", "attendance.greeting_length", "attendance.hours", "attendance.ip_once", "attendance.max_points", "attendance.min_points", "attendance.mode", "attendance.multiplier", "attendance.page_size", "attendance.rps.draw_bonus", "attendance.rps.draw_points", "attendance.rps.lose_bonus", "attendance.rps.lose_points", "attendance.rps.max_length", "attendance.rps.min_length", "attendance.rps.phrases", "attendance.rps.win_bonus", "attendance.rps.win_points", "attendance.streak_bonus", "attendance.streak_days", "banner.stats_flush_seconds", "block.enabled", "block.max_blocks", "block.member_days", "block.min_level", "block.min_points", "block.period_days", "block.period_limit", "block.points", "board.copy_move_comment", "board.count_cache_minutes", "board.edited_mark_days", "board.inquiry_lookup_failures", "board.inquiry_lookup_lock_minutes", "bot_block.block_empty", "bot_block.user_agents", "comment.max_length", "comment.max_replies", "comment.min_length", "comment.order", "comment.page_size", "db.lock_timeout_seconds", "db.slow_query_seconds", "db.statement_timeout_seconds", "editor.features", "footer.links", "footer.text", "footer.top", "giveaway.loser_fee_percent", "giveaway.max_cost_points", "home.cache_minutes", "home.left", "home.right", "image.hotlink_allowed_hosts", "image.hotlink_block", "log.access_retention_months", "log.admin_retention_months", "log.attendance_retention_months", "log.audit_retention_months", "log.download_retention_months", "log.error_retention_months", "log.mcp_usage_retention_months", "log.point_retention_months", "log.rate_limit_retention_months", "log.search_retention_months", "log.search_stats_retention_months", "log.slow_query_retention_months", "login.failure_window_minutes", "login.keep_days", "login.keep_enabled", "login.lock_minutes", "login.max_failures_per_account", "login.max_failures_per_account_ip", "login.max_failures_per_ip", "login.password_reveal", "mail.daily_limit", "mail.find_username_body", "mail.find_username_subject", "mail.from", "mail.host", "mail.password_reset_body", "mail.password_reset_subject", "mail.port", "mail.reauth_body", "mail.reauth_subject", "mail.security", "mail.site_url", "mail.username", "mail.verification_body", "mail.verification_subject", "marketing.channels", "marketing.consent_notice_body", "marketing.consent_notice_subject", "marketing.footer", "mcp.allowed_app_hosts", "mcp.comment_max", "mcp.content_max_chars", "mcp.guest_enabled", "mcp.guest_rate_limits", "mcp.member_enabled", "mcp.member_rate_limits", "mcp.rate_block_minutes", "member.bio_enabled", "member.bio_max_length", "member.email_verification", "member.email_verification_hours", "member.icon_enabled", "member.icon_height", "member.icon_max_kb", "member.icon_max_width", "member.nickname_change_wait", "member.nickname_max_length", "member.purge_after_days", "member.show_level", "member.signature_enabled", "member.signature_max_length", "member.signup_limits", "member.unread_sync_hours", "member.unverified_purge_days", "message.compose_notice", "message.daily_send_limit", "message.keep_limit", "message.max_length", "message.page_size", "message.retention_months", "minigame.comment_bot.boards", "minigame.comment_bot.daily", "minigame.comment_bot.enabled", "minigame.comment_bot.max_points", "minigame.comment_bot.member", "minigame.comment_bot.message", "minigame.comment_bot.min_points", "minigame.comment_bot.percent", "minigame.snail.daily_plays", "minigame.snail.enabled", "minigame.snail.first_times", "minigame.snail.max_bet", "minigame.snail.min_bet", "minigame.snail.second_times", "minigame.snail.snails", "minigame.snail.third_points", "notification.retention_days", "point.comment_article_days", "point.enabled", "point.expire_days", "point.gift_enabled", "point.gift_fee_percent", "point.gift_limit_count", "point.gift_limit_days", "point.gift_max", "point.gift_min", "point.gift_min_level", "point.login", "point.message_daily_limit", "point.message_send", "policy.collection", "policy.email_refusal", "policy.inquiry", "policy.marketing", "policy.marketing.enabled", "policy.privacy", "policy.terms", "policy.third_party", "policy.third_party.enabled", "posting.article_limits", "posting.article_new_member_limits", "posting.article_visitor_limits", "posting.article_visitor_total_limits", "posting.article_wait", "posting.comment_limits", "posting.comment_new_member_limits", "posting.comment_visitor_limits", "posting.comment_visitor_total_limits", "posting.comment_wait", "posting.message_wait", "posting.new_member_days", "posting.new_member_message_daily_limit", "presence.window_minutes", "ranking.size", "report.daily_limit", "report.false_days", "report.false_limit", "report.member_days", "report.messages", "report.min_points", "report.reasons", "report.reported_days", "report.same_member_days", "search.bigram_enabled", "search.count_limit", "search.popular_size", "security.admin_otp_required", "security.failure_cooldown_minutes", "security.rate_limit_alert_minutes", "seo.robots_txt", "site.description", "site.icon",
                "site.language", "site.menu", "site.prefetch_posts", "site.theme", "site.time_zone", "site.title", "social.apple.enabled", "social.google.enabled",
>>>>>>> origin/main
                "social.kakao.enabled", "social.naver.enabled", "social.signup_wait_minutes", "turnstile.enabled", "turnstile.exempt_agents", "turnstile.fail_open_minutes",
                "turnstile.fail_open_places",
                "turnstile.pass_hours", "turnstile.places", "turnstile.secret_key", "turnstile.site_key", "visit.show_in_sidebar", "web.not_found_limits", "web.rate_block_minutes", "web.rate_limits", "web.write_rate_limits", "word_filter.allowed", "word_filter.content", "word_filter.nickname", "word_filter.popular_hidden", "word_filter.search", "word_filter.search_hidden");
        // A setting with fixed values carries them for the settings screen's radio buttons.
        assertThat(json.read("$[" + keys.indexOf("attendance.mode") + "].choices[*].value", java.util.List.class))
                .containsExactly("greeting", "rps");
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
        var json = JsonPath.parse(get(PATH, "test-admin").body());
        List<String> keys = json.read("$[*].settingKey");
        assertThat((String) json.read("$[" + keys.indexOf("editor.features") + "].page")).isEqualTo("/admin/editor");
        assertThat((String) json.read("$[" + keys.indexOf("report.reasons") + "].page")).isEqualTo("/admin/reports");
        assertThat((Object) json.read("$[" + keys.indexOf("board.count_cache_minutes") + "].page")).isNull();

        var page = send(request(PAGE, "test-admin").setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).body();
        assertThat(page).contains("href=\"/admin/editor\" class=\"setting-page", "editor.features 수정 (설정 화면으로)",
                        "href=\"/admin/reports\" class=\"setting-page", "href=\"/admin/mail\" class=\"setting-page")
                .doesNotContain("aria-label=\"editor.features 수정\"")
                .contains("aria-label=\"board.count_cache_minutes 수정\"");
    }

    @Test
    void superAdminCanAccessTheSettingsApi() throws Exception {
        assertThat(get(PATH, "test-super-admin").statusCode()).isEqualTo(200);
    }

    @Test
    void settingsPageRequiresAnActiveAdministrator() throws Exception {
        var anonymous = send(request(PAGE, null).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
        assertThat(anonymous.statusCode()).isEqualTo(302);
        assertThat(anonymous.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                assertThat(value).endsWith("/admin/login"));
        assertThat(get(PAGE, "test-member").statusCode()).isEqualTo(403);
        assertThat(get(PAGE, "test-inactive-admin").statusCode()).isEqualTo(403);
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
                    "id=\"settingKey\"", "id=\"settingValue\"",
                    "name=\"settingValueBoolean\" value=\"true\"", "name=\"settingValueBoolean\" value=\"false\"");
            assertThat(page.body()).satisfies(inOrder("<aside class=\"sidebar ", "id=\"content\"", "id=\"setting-form\""))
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
            var problem = assertProblem(response, 400, "요청 필드 검증에 실패했습니다.");
            List<String> errors = problem.read("$.errors.settingValue");
            assertThat(errors).isNotEmpty();
            assertThat(repository.findById(key).orElseThrow().getSettingValue()).isEqualTo(value);
        } finally {
            restoreSetting(key, "");
        }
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

        var problem = assertProblem(response, 400, "요청 필드 검증에 실패했습니다.");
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
