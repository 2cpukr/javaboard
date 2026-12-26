package com.javaboard.controller.attachment;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.attachment.UploadUsage;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attachment.UploadQuota;
import com.javaboard.service.attachment.UploadUsageRetention;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Each member's daily upload limits (files and MB, site settings) count web editor images and attachments together,
 * refuse past them with what is left, and are shown to administrators on /admin/upload-usage. Usernames start with
 * "uq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UploadQuotaTest extends BoardWebTest {

    private static final String ADMIN = "uq-admin";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UploadQuota quota;

    @Autowired
    private UploadUsageRepository usage;

    @Autowired
    private UploadUsageRetention retention;

    private Board rich;

    @BeforeAll
    void seed() {
        members(Map.of("uq-writer", "올림이", "uq-big", "큰올림이", "uq-many", "여럿올림이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("uq_group", "업로드 그룹");
        rich = boardRepository.save(new Board(group, "uq_rich", new BoardSettings("uq_rich", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF,
                new BoardEditor(ContentFormat.RICH, 1))));
    }

    @AfterEach
    void restoreSettings() {
        setting(UploadQuota.COUNT_KEY, "100");
        setting(UploadQuota.MEGABYTES_KEY, "200");
        jdbcTemplate.update("DELETE FROM upload_usage");
    }

    private void setting(String key, String value) {
        siteSettings().set(key, value);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    private HttpResponse<String> uploadPng(HttpClient client) throws Exception {
        var action = "/boards/uq_rich/images";
        return submitMultipart(client, "/boards/uq_rich/write", action, Map.of(),
                List.of(new Part("file", "사진.png", "image/png", png(2, 2))), request(action));
    }

    private Long id(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    @Test
    void uploadsPastTheDailyFileCountAreRefusedWithAPlainMessage() throws Exception {
        setting(UploadQuota.COUNT_KEY, "2");
        var writer = member("uq-writer");
        assertThat(uploadPng(writer).statusCode()).isEqualTo(200);
        assertThat(uploadPng(writer).statusCode()).isEqualTo(200);

        var third = uploadPng(writer);
        assertThat(third.statusCode()).isEqualTo(429);
        assertThat(third.body()).contains("오늘 올릴 수 있는 파일 수(2개)를 모두 썼습니다");
        assertThat(jdbcTemplate.queryForObject("SELECT upload_count FROM upload_usage WHERE user_id = ?",
                Integer.class, id("uq-writer"))).isEqualTo(2);

        var fromApp = appMultipart("POST", "/api/v1/boards/uq_rich/images", appToken("uq-writer", PASSWORD),
                List.of(new Part("file", "그림.png", "image/png", png(2, 2))));
        assertThat(fromApp.statusCode()).as("the app's uploads count too").isEqualTo(429);

        setting(UploadQuota.COUNT_KEY, "0");
        assertThat(uploadPng(writer).statusCode()).as("0 turns the limit off").isEqualTo(200);
    }

    /** The web editor sends a few pictures at once, and the first ones of a day make that day's row together. */
    @Test
    void theDaysFirstPicturesInParallelAreTakenUpToTheLimit() throws Exception {
        setting(UploadQuota.COUNT_KEY, "4");
        var writer = member("uq-many");
        // Its first page puts a value into the session, which H2 cannot take from several requests at once.
        page(writer, "/boards/uq_rich/write");
        var answers = InParallel.run(6, n -> uploadPng(writer).statusCode());
        assertThat(answers).filteredOn(status -> status == 200).hasSize(4);
        assertThat(answers).filteredOn(status -> status == 429).hasSize(2);
        assertThat(jdbcTemplate.queryForList("SELECT upload_count FROM upload_usage WHERE user_id = ?",
                Integer.class, id("uq-many"))).containsExactly(4);
    }

    @Test
    void uploadsPastTheDailySizeAreRefusedWithWhatIsLeftAndManyFilesCountTogether() {
        setting(UploadQuota.MEGABYTES_KEY, "1");
        var member = id("uq-big");
        quota.use(member, 2, 600 * 1024);
        assertThatThrownBy(() -> quota.use(member, 1, 500 * 1024))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("오늘 올릴 수 있는 용량(1MB)을 넘습니다")
                .hasMessageContaining("남은 용량은");
        setting(UploadQuota.COUNT_KEY, "3");
        assertThatThrownBy(() -> quota.use(member, 2, 1))
                .hasMessageContaining("오늘은 파일을 1개만 더 올릴 수 있습니다");
        quota.use(member, 1, 1);
        quota.use(null, 50, 1);
        assertThat(jdbcTemplate.queryForObject("SELECT upload_count FROM upload_usage WHERE user_id = ?",
                Integer.class, member)).isEqualTo(3);
    }

    @Test
    void administratorsSeeEachMembersUploadsOfAPeriod() throws Exception {
        quota.use(id("uq-writer"), 3, 2048);
        quota.use(id("uq-big"), 1, 5 * 1024 * 1024);
        var html = send(request("/admin/upload-usage", ADMIN, PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).body();
        assertThat(html).contains("업로드 사용량", "100개", "200MB", "큰올림이", "올림이", "5MB", "2KB");
        assertThat(html.indexOf("큰올림이")).isLessThan(html.indexOf(">올림이<"));

        usage.save(new UploadUsage(id("uq-writer"), quota.today().minusDays(10), 4, 6 * 1024 * 1024));
        var month = send(request("/admin/upload-usage?from=" + quota.today().minusDays(10) + "&to=" + quota.today(), ADMIN, PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).body();
        assertThat(month).as("a member's days are one row").contains("<span class=\"usage-total\">2</span>명", ">7</td>", "6MB");
        assertThat(month.indexOf(">올림이<")).isLessThan(month.indexOf("큰올림이"));

        var earlier = send(request("/admin/upload-usage?from=" + quota.today().minusDays(5) + "&to="
                + quota.today().minusDays(1), ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).body();
        assertThat(earlier).contains("이 기간에 업로드한 회원이 없습니다.");
        assertThat(send(request("/admin/upload-usage", "uq-writer", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).statusCode()).isNotEqualTo(200);
    }

    @Test
    void usageIsKeptForAsManyMonthsAsTheAdministratorSets() {
        var member = id("uq-writer");
        for (var day : List.of(quota.today(), quota.today().minusMonths(12), quota.today().minusMonths(12).minusDays(1))) {
            usage.save(new UploadUsage(member, day, 1, 1));
        }
        assertThat(retention.removeOld()).as("12 months by default").isEqualTo(1);
        siteSettings().set(UploadUsageRetention.KEY, "3");
        try {
            assertThat(retention.removeOld()).isEqualTo(1);
            assertThat(usage.findByUserIdAndUsageDate(member, quota.today())).isPresent();
        } finally {
            siteSettings().set(UploadUsageRetention.KEY, "12");
        }
    }
}
