package com.javaboard.controller.adcheck;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.adcheck.AdCheckSettings;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.report.ReportRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI로 광고 글 찾기: only on a board that asks for it, a suspicious post is reported once and stays where it is, people
 * decide; what the AI is sent says nothing of who wrote it. Usernames start with "adchk-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdCheckWebTest extends BoardWebTest {

    private static final String AD = "{\"score\":85,\"reason\":\"업체 <링크>로 이끎\"}";
    private static final String SURE = "{\"score\":90,\"reason\":\"업체 홍보\"}";
    private static final String NO_AD = "{\"score\":79,\"reason\":\"제품 이야기\"}";

    @MockitoBean
    private AiChat ai;
    @Autowired
    private List<OutboxHandler> handlers;

    private Board on;
    private Board off;

    @BeforeAll
    void seed() {
        members(Map.of("adchk-writer", "광고올림", "adchk-reader", "광고봄", "adchk-manager", "광고지기"));
        menuAdmin("adchk-admin", PASSWORD);
        var group = openGroup("adchk_group", "광고 그룹");
        on = board(group, "adchk_on", "광고 켠 곳", true);
        off = board(group, "adchk_off", "광고 끈 곳", true);
        grantDefaults("BOARD", on.getId());
        grantDefaults("BOARD", off.getId());
        allow("BOARD", on.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("adchk-manager"));
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE, secret_mode = 'OPTIONAL' WHERE id = ?", on.getId());
    }

    @BeforeEach
    void answersAd() {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 500);
        siteSettings().put(AdCheckSettings.REPORT_KEY, 80);
        siteSettings().put(AdCheckSettings.SECRET_KEY, 90);
        jdbcTemplate.update("DELETE FROM ad_check_days");
        jdbcTemplate.update("DELETE FROM outbox_jobs WHERE kind = 'AD_CHECK'");
        when(ai.configured(any())).thenReturn(true);
        answer(AD);
        clearInvocations(ai);
    }

    private void answer(String json) {
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().readTree(json));
    }

    private long post(HttpClient client, Board board, String title, String content) throws Exception {
        long id = write(client, board, title, content);
        looked();
        return id;
    }

    /** Waits for the posts queued so far: they are looked at in the background. */
    private void looked() throws InterruptedException {
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE kind = 'AD_CHECK'", Integer.class) > 0) {
            assertThat(Instant.now()).as("a post still waits").isBefore(giveUp);
            Thread.sleep(20);
        }
    }

    private List<Map<String, Object>> reports(long article) {
        return jdbcTemplate.queryForList("SELECT id, reporter_id, reason, detail, status, by_ai FROM board_reports "
                + "WHERE target_type = 'ARTICLE' AND target_id = ?", article);
    }

    private void askedTimes(int times) {
        verify(ai, times(times)).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void aSuspiciousPostIsReportedAndStaysWhereItIs() throws Exception {
        long article = post(member("adchk-writer"), on, "좋은 업체 소개", "여기로 오세요");
        assertThat(reports(article)).singleElement().satisfies(report -> assertThat(report).containsEntry("REPORTER_ID", null)
                .containsEntry("REASON", "광고 의심 85점").containsEntry("DETAIL", "업체 <링크>로 이끎").containsEntry("BY_AI", true));
        assertThat(page(browser(), "/boards/adchk_on/" + article)).contains("여기로 오세요").doesNotContain("광고 의심");

        // The board takes no reports of members, yet its managers get to the list and are told; others are not shown it.
        var manager = member("adchk-manager");
        assertThat(page(manager, "/boards/adchk_on")).contains("/boards/adchk_on/reports");
        assertThat(page(manager, "/boards/adchk_on/reports")).satisfies(inOrder("좋은 업체 소개", "업체 &lt;링크&gt;로 이끎"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'REPORT' AND user_id = ?",
                Integer.class, Long.valueOf(userId("adchk-manager")))).isPositive();
        assertThat(page(member("adchk-reader"), "/boards/adchk_on")).doesNotContain("/boards/adchk_on/reports");
    }

    @Test
    void administratorsSeeWhoSaidItAndCannotCallItAFalseReport() throws Exception {
        long article = post(member("adchk-writer"), on, "관리자가 볼 광고", "본문");
        var admin = browser();
        login(admin, "adchk-admin", PASSWORD);
        var list = page(admin, "/admin/reports?board=" + on.getId());
        assertThat(list).contains("관리자가 볼 광고", "id=\"watched-boards\"", "광고 켠 곳", "업체 &lt;링크&gt;로 이끎").doesNotContain("report-false-toggle");
        var report = "/api/admin/reports/" + reports(article).getFirst().get("ID");
        assertThat(sendJson("PUT", report + "/false", "adchk-admin", PASSWORD, "{\"falseReport\":true}").statusCode()).isEqualTo(409);
        assertThat(sendJson("PUT", report + "/status", "adchk-admin", PASSWORD, "{\"status\":\"DONE\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void onlyTheBoardsThatAskForItAndOnlyWithAKey() throws Exception {
        assertThat(jdbcTemplate.queryForObject("SELECT find_ads FROM boards WHERE id = ?", Boolean.class, off.getId())).isFalse();
        var writer = member("adchk-writer");
        assertThat(reports(post(writer, off, "끈 곳의 글", "본문"))).isEmpty();
        when(ai.configured(any())).thenReturn(false);
        assertThat(reports(post(writer, on, "키 없을 때 글", "본문"))).isEmpty();
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void anOrdinaryPostAndAnAnswerInAnotherFormAreLeftAlone() throws Exception {
        var writer = member("adchk-writer");
        for (var answer : new String[]{NO_AD, "{}", "{\"score\":\"95\"}", "{\"score\":101}"}) {
            answer(answer);
            assertThat(reports(post(writer, on, "사용기", "써 보니 좋네요"))).as(answer).isEmpty();
        }
        askedTimes(4);
    }

    @Test
    void anEditedPostIsLookedAtAgainUntilItIsReportedOnce() throws Exception {
        answer(NO_AD);
        var writer = member("adchk-writer");
        long article = post(writer, on, "고칠 글", "처음엔 멀쩡함");
        answer(AD);
        edit(writer, article, "이제 광고");
        assertThat(reports(article)).hasSize(1);
        jdbcTemplate.update("UPDATE board_reports SET status = 'DONE' WHERE target_id = ? AND target_type = 'ARTICLE'", article);
        edit(writer, article, "또 고침");
        assertThat(reports(article)).as("people have decided").hasSize(1);
        askedTimes(2);
    }

    private void edit(HttpClient client, long article, String content) throws Exception {
        var path = "/boards/adchk_on/" + article + "/edit";
        assertThat(submitForm(client, path, path, fields("고칠 글", content, false)).statusCode()).isEqualTo(302);
        looked();
    }

    @Test
    void secretPostsAndThoseOfWhoRunsTheBoardAreNotSent() throws Exception {
        post(member("adchk-manager"), on, "지기의 글", "본문");
        var form = fields("비밀", "비밀 본문", false);
        form.put("secret", "true");
        var path = "/boards/adchk_on/write";
        submitForm(member("adchk-writer"), path, path, form);
        looked();
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void whoWroteItAndContactsAreNotSent() throws Exception {
        post(member("adchk-writer"), on, "문의 010-1234-5678", "메일 sell.me@adchk.example.com 으로");
        var sent = ArgumentCaptor.forClass(String.class);
        verify(ai).ask(any(), any(), sent.capture(), anyInt());
        assertThat(sent.getValue()).contains("광고 켠 곳", "문의 (전화번호)", "메일 (이메일) 으로")
                .doesNotContain("adchk-writer", "광고올림", "1234", "sell.me");
    }

    @Test
    void theDaysLimitHolds() throws Exception {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 1);
        var writer = member("adchk-writer");
        assertThat(reports(post(writer, on, "한도 안", "본문"))).hasSize(1);
        assertThat(reports(post(writer, on, "한도 밖", "본문"))).isEmpty();
        askedTimes(1);
        assertThat(jdbcTemplate.queryForObject("SELECT asked FROM ad_check_days", Integer.class)).isOne();
    }

    @Test
    void theAisWordDoesNotCountAgainstTheAuthor() throws Exception {
        jdbcTemplate.update("UPDATE boards SET use_report = TRUE WHERE id = ?", off.getId());
        siteSettings().put(ReportRules.REPORTED_DAYS_KEY, 7);
        members(Map.of("adchk-honest", "억울함"));
        var honest = member("adchk-honest");
        assertThat(reports(post(honest, on, "잘못 본 글", "본문"))).hasSize(1);
        long other = post(member("adchk-reader"), off, "신고할 글", "본문");
        assertThat(page(honest, "/boards/adchk_off/" + other + "/report")).contains("name=\"reason\"");
        assertThat(page(honest, "/my/reports")).doesNotContain("잘못 본 글");
    }

    @Test
    void theAppTellsTheAuthorAndTakesTheirAnswer() throws Exception {
        answer(SURE);
        long article = post(member("adchk-writer"), on, "앱에서 보는 광고", "본문");
        var post = "/api/v1/boards/adchk_on/articles/" + article;
        var token = appToken("adchk-writer", PASSWORD);
        assertThat(appCall("GET", post, token, null).body()).contains("\"heldAd\":\"CLOSED\"");
        assertThat(appCall("POST", post + "/not-ad", null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", post + "/not-ad", appToken("adchk-reader", PASSWORD), null).statusCode()).isEqualTo(404);
        var answered = appCall("POST", post + "/not-ad", token, null);
        assertThat(answered.statusCode()).as(answered.body()).isEqualTo(200);
        assertThat(answered.body()).contains("\"state\":\"OBJECTED\"");
        assertThat(appCall("GET", post, token, null).body()).contains("\"heldAd\":\"OBJECTED\"");

        // The managers read the post, but it says so to its author only.
        var managers = appCall("GET", post, appToken("adchk-manager", PASSWORD), null);
        assertThat(managers.statusCode()).isEqualTo(200);
        assertThat(managers.body()).doesNotContain("heldAd");
    }

    private boolean secret(long article) {
        return jdbcTemplate.queryForObject("SELECT is_secret FROM articles WHERE id = ?", Boolean.class, article);
    }

    private int told(String type, String username, long target) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = ? AND user_id = ? AND target_id = ?",
                Integer.class, type, Long.valueOf(userId(username)), target);
    }

    @Test
    void aHighScoreClosesThePostAndItsAuthorMayAnswerButNotOpenIt() throws Exception {
        answer(SURE);
        var writer = member("adchk-writer");
        long article = post(writer, on, "거의 확실한 광고", "본문");
        var post = "/boards/adchk_on/" + article;
        assertThat(reports(article).getFirst()).containsEntry("REASON", "광고 의심 90점, 비밀글로 바꿈");
        assertThat(get(browser(), post).statusCode()).isEqualTo(403);
        assertThat(told("POST_CLOSED", "adchk-writer", article)).isOne();
        assertThat(page(writer, post)).contains("id=\"ai-held\"", "AI의 평가라 틀릴 수 있습니다", "광고가 아닙니다</button>");

        // Neither an edit without the tick nor the author's button opens it.
        var edit = post + "/edit";
        submitForm(writer, edit, edit, fields("거의 확실한 광고", "고침", false));
        looked();
        assertThat(secret(article)).isTrue();
        assertThat(submitForm(writer, post, post + "/secret", Map.of("secret", "false")).statusCode()).isNotEqualTo(302);
        assertThat(secret(article)).isTrue();

        // Somebody else cannot answer for them.
        submitForm(member("adchk-reader"), "/boards/adchk_on", post + "/not-ad", Map.of());
        assertThat(page(writer, post)).contains("광고가 아닙니다</button>");
        submitForm(writer, post, post + "/not-ad", Map.of());
        assertThat(page(writer, post)).contains("관리자에게 알렸습니다").doesNotContain("광고가 아닙니다</button>");
        var manager = member("adchk-manager");
        // Apart from the AI's reason, in a box of its own, on both lists; not under a report nobody answered.
        post(writer, on, "대답하지 않은 광고", "본문");
        var admin = browser();
        login(admin, "adchk-admin", PASSWORD);
        for (var list : List.of(page(manager, "/boards/adchk_on/reports"), page(admin, "/admin/reports?board=" + on.getId()))) {
            assertThat(list).contains("대답하지 않은 광고").containsOnlyOnce("report-objected")
                    .containsPattern("report-objected[^>]*>글쓴이가 광고가 아니라고 알려 왔습니다\\.</p>");
        }
        assertThat(told("REPORT", "adchk-manager", (Long) reports(article).getFirst().get("ID"))).isEqualTo(2);
    }

    @Test
    void sayingThatNothingIsWrongOpensItForGood() throws Exception {
        answer(SURE);
        var writer = member("adchk-writer");
        long article = post(writer, on, "잘못 닫힌 글", "본문");
        var report = "/api/admin/reports/" + reports(article).getFirst().get("ID") + "/status";
        assertThat(sendJson("PUT", report, "adchk-admin", PASSWORD, "{\"status\":\"NO_ACTION\"}").statusCode()).isEqualTo(200);
        assertThat(page(browser(), "/boards/adchk_on/" + article)).contains("잘못 닫힌 글");
        assertThat(told("POST_REOPENED", "adchk-writer", article)).isOne();
        var edit = "/boards/adchk_on/" + article + "/edit";
        submitForm(writer, edit, edit, fields("잘못 닫힌 글", "고침", false));
        looked();
        assertThat(secret(article)).as("the AI does not close it again").isFalse();
        askedTimes(1);
    }

    /** The home page (newest posts and the board's box), 최근 게시글, and the app's home and newest posts. */
    private void newestPosts(HttpClient client, String token, String title, boolean shown) throws Exception {
        var places = Map.of("/", page(client, "/"), "/recent", page(client, "/recent"),
                "app home", appCall("GET", "/api/v1/home", token, null).body(),
                "app recent", appCall("GET", "/api/v1/recent", token, null).body());
        places.forEach((place, body) -> assertThat(body.contains(title)).as(place + ": " + title).isEqualTo(shown));
    }

    @Test
    void aPostTheAiClosedIsNotAmongTheNewestUntilItIsOpened() throws Exception {
        var writer = member("adchk-writer");
        var token = appToken("adchk-writer", PASSWORD);
        var form = fields("스스로 고른 비밀글", "본문", false);
        form.put("secret", "true");
        submitForm(writer, "/boards/adchk_on/write", "/boards/adchk_on/write", form);
        answer(SURE);
        long article = post(writer, on, "최근글에서 빠질 광고", "본문");
        assertThat(secret(article)).isTrue();

        // Its author's too; the board's own list keeps it, and a secret post of the author's own choice stays.
        newestPosts(writer, token, "최근글에서 빠질 광고", false);
        newestPosts(browser(), null, "최근글에서 빠질 광고", false);
        newestPosts(writer, token, "스스로 고른 비밀글", true);
        assertThat(page(browser(), "/boards/adchk_on")).contains("최근글에서 빠질 광고");

        var report = "/api/admin/reports/" + reports(article).getFirst().get("ID") + "/status";
        assertThat(sendJson("PUT", report, "adchk-admin", PASSWORD, "{\"status\":\"DONE\"}").statusCode()).isEqualTo(200);
        newestPosts(writer, token, "최근글에서 빠질 광고", false);
        assertThat(sendJson("PUT", report, "adchk-admin", PASSWORD, "{\"status\":\"NO_ACTION\"}").statusCode()).isEqualTo(200);
        newestPosts(writer, token, "최근글에서 빠질 광고", true);
    }

    @Test
    void aManagerOpensItOnThePostOrConfirmsIt() throws Exception {
        answer(SURE);
        var writer = member("adchk-writer");
        var manager = member("adchk-manager");
        long opened = post(writer, on, "글에서 여는 글", "본문");
        var post = "/boards/adchk_on/" + opened;
        submitForm(manager, post, post + "/secret", Map.of("secret", "false"));
        assertThat(secret(opened)).isFalse();
        assertThat(told("POST_REOPENED", "adchk-writer", opened)).isOne();

        long confirmed = post(writer, on, "진짜 광고", "본문");
        var report = "/api/admin/reports/" + reports(confirmed).getFirst().get("ID") + "/status";
        assertThat(sendJson("PUT", report, "adchk-admin", PASSWORD, "{\"status\":\"DONE\"}").statusCode()).isEqualTo(200);
        assertThat(page(writer, "/boards/adchk_on/" + confirmed)).contains("관리자가 광고로 확인해").doesNotContain("광고가 아닙니다</button>");
    }

    @Test
    void zeroClosesNothingAndABoardWithoutSecretPostsIsClosedToo() throws Exception {
        answer(SURE);
        var writer = member("adchk-writer");
        siteSettings().put(AdCheckSettings.SECRET_KEY, 0);
        long open = post(writer, on, "비밀글 안 씀", "본문");
        assertThat(secret(open)).isFalse();
        assertThat(reports(open)).hasSize(1);
        siteSettings().put(AdCheckSettings.SECRET_KEY, 90);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OFF' WHERE id = ?", on.getId());
        try {
            assertThat(secret(post(writer, on, "비밀글 끈 게시판", "본문"))).isTrue();
        } finally {
            jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", on.getId());
        }
    }

    /** The AI answers {@code whileAsked} only after the author's edit; what it is asked later is no advertisement. */
    private long editedWhileAsked(String title, String whileAsked) throws Exception {
        var started = new CountDownLatch(1);
        var edited = new CountDownLatch(1);
        var json = JsonMapper.builder().build();
        when(ai.ask(any(), any(), anyString(), anyInt())).thenAnswer(call -> {
            if (!call.<String>getArgument(2).contains("광고 문구")) {
                return json.readTree(NO_AD);
            }
            started.countDown();
            assertThat(edited.await(10, TimeUnit.SECONDS)).isTrue();
            return json.readTree(whileAsked);
        });
        var writer = member("adchk-writer");
        long article = write(writer, on, title, "광고 문구");
        try {
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
            var path = "/boards/adchk_on/" + article + "/edit";
            assertThat(submitForm(writer, path, path, fields(title, "고친 이야기", false)).statusCode()).isEqualTo(302);
        } finally {
            edited.countDown();
        }
        looked();
        return article;
    }

    @Test
    void whatTheAiSaysOfTheWordsBeforeAnEditIsNotAppliedToTheNewOnes() throws Exception {
        for (var verdict : new String[]{SURE, AD}) {
            clearInvocations(ai);
            long article = editedWhileAsked("묻는 사이 고친 글", verdict);
            assertThat(secret(article)).as(verdict).isFalse();
            assertThat(reports(article)).as(verdict).isEmpty();
            var asked = ArgumentCaptor.forClass(String.class);
            verify(ai, times(2)).ask(any(), any(), asked.capture(), anyInt());
            assertThat(asked.getAllValues().getLast()).as("the new words are looked at").contains("고친 이야기");
        }
    }

    @Test
    void aBoardRenamedMeanwhileIsNoEdit() throws Exception {
        var json = JsonMapper.builder().build();
        when(ai.ask(any(), any(), anyString(), anyInt())).thenAnswer(call -> {
            jdbcTemplate.update("UPDATE boards SET name = '광고 켠 곳 2' WHERE id = ?", on.getId());
            return json.readTree(AD);
        });
        try {
            assertThat(reports(post(member("adchk-writer"), on, "이름 바뀐 게시판의 글", "본문"))).hasSize(1);
        } finally {
            jdbcTemplate.update("UPDATE boards SET name = '광고 켠 곳' WHERE id = ?", on.getId());
        }
    }

    @Test
    void aTryThatNoAiAnswersIsNotCountedForTheDay() throws Exception {
        siteSettings().put(AdCheckSettings.LIMIT_KEY, 1);
        when(ai.ask(any(), any(), anyString(), anyInt())).thenThrow(AiChat.Unavailable.class);
        var writer = member("adchk-writer");
        long waiting = write(writer, on, "장애 때 쓴 글", "본문");
        // The queue's own try comes first (two at once would both want the one question left); its next is in a minute.
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.update("DELETE FROM outbox_jobs WHERE kind = 'AD_CHECK' AND attempts > 0 AND claimed_at IS NULL") == 0) {
            assertThat(Instant.now()).as("the failed try is not written down").isBefore(giveUp);
            Thread.sleep(20);
        }
        var handler = handlers.stream().filter(each -> each.kind().equals("AD_CHECK")).findFirst().orElseThrow();
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> handler.send(String.valueOf(waiting))).isInstanceOf(AiChat.Unavailable.class);
        }
        askedTimes(4);
        assertThat(jdbcTemplate.queryForObject("SELECT asked FROM ad_check_days", Integer.class)).isZero();
        doReturn(JsonMapper.builder().build().readTree(AD)).when(ai).ask(any(), any(), anyString(), anyInt());
        assertThat(reports(post(writer, on, "다시 답할 때 쓴 글", "본문"))).hasSize(1);
    }
}
