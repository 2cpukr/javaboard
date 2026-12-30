package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.skin.JobBoardSkin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 구인 (skin "jobs"): a post has a closing date starting the board's default period ahead (28 days unless set); its
 * author or a board manager closes it at once; a closed post or one past its date shows its content only to its
 * author, the board's managers and those who commented, and everyone else sees only the notice (also no search
 * snippet). Usernames start with "job-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JobBoardTest extends BoardWebTest {

    private static final String LIST = "/boards/job_board";
    private static final String WRITE = LIST + "/write";

    private Board jobs;

    @BeforeAll
    void seed() {
        members(Map.of("job-poster", "구인담당자", "job-applicant", "지원자", "job-other", "구직구경꾼", "job-manager", "구인지기"));
        BoardGroup group = openGroup("job_group", "구인 그룹");
        jobs = board(group, "job_board", "구인", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", JobBoardSkin.ID, jobs.getId());
        allow("BOARD", jobs.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("job-manager"));
        grantDefaults("BOARD", jobs.getId());
    }

    @AfterEach
    void defaults() {
        jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", jobs.getId());
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    private static Map<String, String> job(String title, String content, LocalDate deadline) {
        var fields = fields(title, content, false);
        fields.put("extras[deadline]", deadline.toString());
        return fields;
    }

    private long post(String title, String content, LocalDate deadline) throws Exception {
        return postId(submitForm(member("job-poster"), WRITE, WRITE, job(title, content, deadline)));
    }

    private static String path(long id) {
        return LIST + "/" + id;
    }

    @Test
    void aNewPostStartsWithTheBoardsPeriodAndTakesDatesWithinAYear() throws Exception {
        var poster = member("job-poster");
        assertThat(page(poster, WRITE)).contains("value=\"" + today().plusDays(28) + "\"");
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE id = ?", JobBoardSkin.DEFAULT_DAYS + "=14", jobs.getId());
        assertThat(page(poster, WRITE)).contains("value=\"" + today().plusDays(14) + "\"");

        var past = submitForm(poster, WRITE, WRITE, job("어제 마감", "내용", today().minusDays(1)));
        assertThat(past.statusCode()).isEqualTo(200);
        assertThat(past.body()).contains("extra-deadline-error", "마감일은 오늘 이후로 입력하세요.");
        var far = submitForm(poster, WRITE, WRITE, job("먼 마감", "내용", today().plusDays(JobBoardSkin.MAX_DAYS + 1)));
        assertThat(far.body()).contains("마감일은 365일 안으로 입력하세요.");
        var none = submitForm(poster, WRITE, WRITE, fields("날짜 없음", "내용", false));
        assertThat(none.body()).contains("마감일 칸을 입력하세요.");

        long id = post("오늘 마감", "오늘까지 받습니다", today());
        assertThat(page(member("job-other"), path(id))).contains("오늘까지 받습니다", "모집중");
        assertThat(page(member("job-other"), LIST)).contains("~" + today().getMonthValue() + "." + today().getDayOfMonth());
    }

    @Test
    void closingShowsTheContentOnlyToThePosterCommentersAndManagers() throws Exception {
        long id = post("개발자 구합니다", "연락처 010-0000-0000", today().plusDays(10));
        var applicant = member("job-applicant");
        assertThat(location(submitForm(applicant, path(id), path(id) + "/comments", Map.of("content", "지원합니다"))))
                .startsWith(path(id) + "?c=");
        var other = member("job-other");
        assertThat(submitForm(other, path(id), path(id) + "/close", Map.of()).statusCode()).isEqualTo(403);

        var poster = member("job-poster");
        assertThat(page(poster, path(id))).contains("job-close");
        assertThat(location(submitForm(poster, path(id), path(id) + "/close", Map.of()))).isEqualTo(path(id));
        assertThat(jdbcTemplate.queryForObject("SELECT extra_1 FROM articles WHERE id = ?", String.class, id))
                .isEqualTo(JobBoardSkin.CLOSED);
        assertThat(lastAudit("JOB_CLOSE")).containsEntry("TARGET_ID", String.valueOf(id));

        var closed = page(other, path(id));
        assertThat(closed).contains("개발자 구합니다", JobBoardSkin.CLOSED_NOTICE, "closed-notice")
                .as("only a title is left: not for search engines").contains("<meta name=\"robots\" content=\"noindex\">")
                .doesNotContain("010-0000-0000", "지원합니다");
        assertThat(page(browser(), path(id))).as("a visitor's has 목록 at both ends")
                .contains(JobBoardSkin.CLOSED_NOTICE).containsPattern("(?s)list-button.*list-button").doesNotContain("010-0000-0000");
        assertThat(submitForm(other, LIST, path(id) + "/comments", Map.of("content", "저도요")).statusCode()).isEqualTo(403);
        assertThat(page(other, LIST)).contains("개발자 구합니다", "마감");

        assertThat(page(applicant, path(id))).contains("010-0000-0000", "지원합니다");
        assertThat(page(member("job-manager"), path(id))).contains("010-0000-0000");
        assertThat(page(poster, path(id))).contains("010-0000-0000").doesNotContain("job-close\"");

        submitForm(poster, path(id), path(id) + "/close", Map.of());
        assertThat(page(poster, path(id))).contains("job-error", JobBoardSkin.CLOSED_NOTICE);
    }

    @Test
    void aPostPastItsDateIsClosedToOthersAndLeftOutOfSearchSnippets() throws Exception {
        long id = post("기한 지난 구인공고", "비밀 연락처 xyz", today().plusDays(3));
        jdbcTemplate.update("UPDATE articles SET extra_date_1 = ? WHERE id = ?", java.sql.Date.valueOf(today().minusDays(1)), id);
        var other = member("job-other");
        assertThat(page(other, path(id))).contains(JobBoardSkin.EXPIRED_NOTICE).doesNotContain("비밀 연락처");
        assertThat(page(other, LIST)).contains("기간 만료");
        // Found by its title only: its text cannot be guessed by searching either (PostLeakSecurityTest).
        // The Korean words, not "xyz": the form tokens in the page are random letters and can hold those by chance.
        var search = "/search?q=" + URLEncoder.encode("구인공고", StandardCharsets.UTF_8);
        assertThat(page(other, search)).contains(path(id)).doesNotContain("비밀 연락처");
        assertThat(page(member("job-poster"), path(id))).contains("비밀 연락처 xyz", "기간 만료").doesNotContain("job-close\"");

        var edit = path(id) + "/edit";
        var poster = member("job-poster");
        assertThat(location(submitForm(poster, edit, edit, job("기한 연장", "비밀 연락처 xyz", today().plusDays(7)))))
                .isEqualTo(path(id));
        assertThat(page(other, path(id))).contains("비밀 연락처 xyz");
    }
}
