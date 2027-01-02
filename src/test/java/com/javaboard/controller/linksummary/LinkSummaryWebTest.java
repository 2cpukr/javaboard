package com.javaboard.controller.linksummary;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.outbox.OutboxJob;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.link.LinkSummaryRemovalRepository;
import com.javaboard.repository.outbox.OutboxJobRepository;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.linksummary.PageReader;
import com.javaboard.service.outbox.OutboxQueue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Links in posts shown as what they lead to: off until an administrator turns it on, for who may read the post, one question to the AI for an address however often it is posted, and the author may take a summary off.
 * Usernames start with "linksum-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LinkSummaryWebTest extends LinkPostsWebTest {

    private static final Optional<String> ENGLISH = Optional.of(
            "<title>News</title><article>" + "The new card draws less power. ".repeat(800) + "</article>");
    private static final String ADMIN = "linksum-admin";
    private static final String MORE = "data-more-of=\"";
    private static final String BOX = "class=\"link-box-about\"";

    @Autowired
    private OutboxQueue queue;

    @Autowired
    private OutboxJobRepository jobs;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private LinkSummaryRemovalRepository removals;

    private Board open;
    private Board closed;
    private Board target;
    private Board higher;
    private Board mine;

    @BeforeAll
    void seed() {
        members(Map.of("linksum-writer", "링크올림", "linksum-reader", "링크봄", "linksum-manager", "링크지기"));
        members().admin(ADMIN, PASSWORD, AdminRole.ADMIN);
        var group = openGroup("linksum_group", "링크 그룹");
        open = board(group, "linksum_open", "링크 공개", true);
        target = board(group, "linksum_target", "링크 옮길 곳", true);
        closed = board(group, "linksum_closed", "링크 회원만", true);
        higher = board(group, "linksum_higher", "링크 높은 레벨", true);
        mine = board(group, "linksum_mine", "링크 내 글만", true);
        grantDefaults("BOARD", open.getId());
        grantDefaults("BOARD", target.getId());
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD", closed.getId(), permission, AclSubjectType.LEVEL, "2");
            allow("BOARD", higher.getId(), permission, AclSubjectType.LEVEL, "3");
        }
        grantDefaults("BOARD", mine.getId());
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", mine.getId());
    }

    private static String link(String page) {
        return "https://news.linksum.example.com/" + page;
    }

    /** The writing form says when a summary comes, only on a board whose links get one. */
    @Test
    void theWritingFormKnowsWhetherLinksGetASummary() throws Exception {
        var writer = member("linksum-writer");
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "left.example.com");
        assertThat(page(writer, "/boards/linksum_open/write")).contains("link-note", "data-no-summary=\"left.example.com x.com");
        assertThat(page(writer, "/boards/linksum_closed/write")).contains("link-note");
        assertThat(page(writer, "/boards/linksum_mine/write")).doesNotContain("link-note");
        List<String> sites = JsonPath.read(appCall("GET", "/api/v1/boards/linksum_open", null, null).body(), "$.noSummarySites");
        assertThat(sites).contains("left.example.com", "x.com", "threads.net").contains("youtube.com", "youtu.be", "tiktok.com", "instagram.com");
        assertThat((Object) JsonPath.read(appCall("GET", "/api/v1/boards/linksum_mine", null, null).body(), "$.noSummarySites")).isNull();
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        assertThat(page(writer, "/boards/linksum_open/write")).doesNotContain("link-note");
        assertThat((Object) JsonPath.read(appCall("GET", "/api/v1/boards/linksum_open", null, null).body(), "$.noSummarySites")).isNull();
    }

    @Test
    void aLinkAloneOnItsLineIsShownAsWhatItLeadsTo() throws Exception {
        var writer = member("linksum-writer");
        var post = post(writer, open, "링크 하나", "이거 보세요\n" + link("one?utm_source=kakao") + "\n문장 속 " + link("two") + " 링크");
        assertThat(page(browser(), post)).satisfies(inOrder("이거 보세요", ">" + link("one") + "</a>", BOX, "가나신문",
                "AI 요약", "메모리 &lt;값&gt; 오름", "hidden>서버용 메모리 가격 15% 오름", "문장 속", link("two")))
                .doesNotContain("link-box-remove", "id=\"link-remove\"");
        verify(pages, times(1)).read(any(), any());
        verify(pages).read(eq(URI.create(link("one"))), any());

        post(writer, open, "같은 링크", link("one"));
        var again = post(member("linksum-reader"), open, "같은 링크 또", link("one?utm_medium=x&utm_source=y"));
        verify(ai, times(1)).ask(any(), any(), anyString(), anyInt());
        assertThat(page(browser(), again)).contains(BOX);
        var app = appCall("GET", "/api/v1" + again.replace("linksum_open/", "linksum_open/articles/"), null, null);
        assertThat(JsonPath.<List<String>>read(app.body(), "$..links[0].title")).containsExactly("메모리 <값> 오름");
    }

    @Test
    void offUntilAnAdministratorTurnsItOn() throws Exception {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM site_settings WHERE setting_key = ?", Integer.class,
                LinkSummarySettings.ENABLED_KEY)).isOne();
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        var writer = member("linksum-writer");
        var post = post(writer, open, "꺼짐", link("off"));
        assertThat(page(writer, post)).contains(link("off")).doesNotContain(BOX);
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
        when(ai.configured(any())).thenReturn(false);
        assertThat(page(writer, post(writer, open, "키 없음", link("off")))).doesNotContain(BOX);
        verify(pages, never()).read(any(), any());
    }

    /** Made in a members' board and in a secret post too, for who may read the post (user decision 2027-01-02). */
    @Test
    void whoMayReadThePostSeesItsSummaries() throws Exception {
        var writer = member("linksum-writer");
        tells("회원신문", "회원만의 기사", "회원만의 요약");
        var members = post(writer, closed, "회원만", link("members"));
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", open.getId());
        tells("비밀신문", "비밀글의 기사", "비밀글의 요약");
        var form = fields("비밀", link("secret"), false);
        form.put("secret", "true");
        var path = "/boards/linksum_open/write";
        var secret = "/boards/linksum_open/" + postId(submitForm(writer, path, path, form));
        summarised();
        verify(pages, times(2)).read(any(), any());
        assertThat(page(writer, members)).contains(BOX, "회원만의 기사");
        assertThat(page(member("linksum-reader"), members)).contains(BOX);
        assertThat(page(writer, secret)).contains(BOX, "비밀글의 기사");
        var reader = member("linksum-reader");
        for (var refused : List.of(get(browser(), members), get(browser(), secret),
                appCall("GET", "/api/v1" + members.replace("linksum_closed/", "linksum_closed/articles/"), null, null))) {
            assertThat(refused.body()).as(refused.uri().toString()).doesNotContain(BOX, "회원신문", "회원만의 기사", link("members"));
        }
        for (var refused : List.of(get(browser(), secret), get(reader, secret), get(reader, "/links"), get(writer, "/links"),
                appCall("GET", "/api/v1" + secret.replace("linksum_open/", "linksum_open/articles/"), appToken("linksum-reader", PASSWORD), null))) {
            assertThat(refused.body()).as(refused.uri().toString()).doesNotContain(BOX, "비밀신문", "비밀글의 기사", link("secret"));
        }
    }

    @Test
    void aBoardNotForEveryMemberIsNotOpened() throws Exception {
        var writer = member("linksum-writer");
        post(writer, open, "모두가 아는 링크", link("known"));
        clearInvocations(pages);
        jdbcTemplate.update("UPDATE users SET member_level = 3 WHERE username = 'linksum-writer'");
        var chosen = post(member("linksum-writer"), higher, "높은 레벨만", link("chosen") + "\n" + link("known"));
        var own = post(writer, mine, "내 글만", link("own") + "\n" + link("known"));
        for (var post : new String[]{chosen, own}) {
            assertThat(page(member("linksum-writer"), post)).as(post).contains(link("known")).doesNotContain(BOX);
        }
        verify(pages, never()).read(any(), any());
    }

    @Test
    void theLimitAndTheSitesLeftOut() throws Exception {
        var writer = member("linksum-writer");
        var post = post(writer, open, "뺄 사이트", link("left-out"));
        assertThat(page(writer, post)).contains(BOX);
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "linksum.example.com");
        assertThat(page(writer, post)).as("already made ones too").doesNotContain(BOX);
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "");
        siteSettings().put(LinkSummarySettings.LIMIT_KEY, 1);
        assertThat(page(writer, post(writer, open, "한도 넘음", link("too-many")))).doesNotContain(BOX);
        verify(ai, times(1)).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void aPageThatCannotBeReadIsLeftForADay() throws Exception {
        when(pages.read(any(), any())).thenReturn(Optional.empty());
        var writer = member("linksum-writer");
        assertThat(page(writer, post(writer, open, "못 읽음", link("broken")))).doesNotContain(BOX);
        post(writer, open, "못 읽음 또", link("broken"));
        verify(pages, times(1)).read(any(), any());
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
        jdbcTemplate.update("UPDATE link_summaries SET tried_at = ? WHERE title IS NULL",
                Timestamp.from(Instant.now().minus(Duration.ofDays(2))));
        post(writer, open, "못 읽음 다음 날", link("broken"));
        verify(pages, times(2)).read(any(), any());
    }

    /** An article behind a login, say: what the page tells of itself, and no AI. */
    @Test
    void aPageWithHardlyAnyTextShowsItsSourceAndTitle() throws Exception {
        when(pages.read(any(), any())).thenReturn(Optional.of("<meta property=\"og:site_name\" content=\"가나신문\">"
                + "<meta property=\"og:title\" content=\"구독자만 &lt;읽는&gt; 기사\"><meta property=\"og:description\" content=\"사이트의 설명\"><p>로그인하세요</p>"));
        var writer = member("linksum-writer");
        var post = post(writer, open, "유료 기사", link("paid"));
        assertThat(page(browser(), post)).satisfies(inOrder(BOX, "가나신문", "구독자만 &lt;읽는&gt; 기사"))
                .doesNotContain("link-box-ai", "link-box-text", "사이트의 설명", "로그인하세요");
        assertThat(detail(browser(), post, link("paid")).statusCode()).isEqualTo(404);

        when(pages.read(any(), any())).thenReturn(Optional.of("<title>Just a moment...</title><p>Checking your browser</p>"));
        assertThat(page(writer, post(writer, open, "봇 확인", link("bot-check")))).doesNotContain(BOX, "Just a moment");
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void aPageTheSiteDoesNotGiveIsLeftForADayToo() throws Exception {
        when(pages.read(any(), any())).thenThrow(new PageReader.Withheld(403));
        var writer = member("linksum-writer");
        assertThat(page(writer, post(writer, open, "막힘", link("withheld")))).contains(link("withheld")).doesNotContain(BOX);
        post(writer, open, "막힘 또", link("withheld"));
        verify(pages, times(1)).read(any(), any());
    }

    @Test
    void aSiteThatWasDownIsReadAgainByItself() throws Exception {
        var page = pages.read(URI.create(link("x")), host -> false);
        when(pages.read(any(), any())).thenThrow(new PageReader.NoAnswer("down"));
        var writer = member("linksum-writer");
        var post = "/boards/linksum_open/" + write(writer, open, "잠깐 죽음", link("down"));
        putOff("1 " + link("down"), Duration.ofMinutes(10));
        assertThat(page(writer, post)).contains(link("down")).doesNotContain(BOX);
        queue.work();
        putOff("2 " + link("down"), Duration.ofMinutes(20));

        reset(pages);
        when(pages.read(any(), any())).thenReturn(page);
        queue.work();
        summarised();
        assertThat(page(writer, post)).contains(BOX);
    }

    @Test
    void aSiteThatStaysDownIsGivenUp() throws Exception {
        siteSettings().put(LinkSummarySettings.RETRY_KEY, "5분, 2시간");
        when(pages.read(any(), any())).thenThrow(new PageReader.NoAnswer("down"));
        write(member("linksum-writer"), open, "아주 죽음", link("dead"));
        putOff("1 " + link("dead"), Duration.ofMinutes(5));
        queue.work();
        putOff("2 " + link("dead"), Duration.ofMinutes(115));
        queue.work();
        summarised();
        verify(pages, times(3)).read(any(), any());
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    /** Waits until the link was put off this long, and lets that time pass. */
    private void putOff(String payload, Duration wait) throws InterruptedException {
        var giveUp = Instant.now().plusSeconds(10);
        while (jobs.findAll().stream().map(OutboxJob::getPayload).noneMatch(payload::equals) || jobs.count() > 1) {
            assertThat(Instant.now()).as("put off").isBefore(giveUp);
            Thread.sleep(20);
        }
        assertThat(dueIn(wait.minusSeconds(60))).isEmpty();
        var job = dueIn(wait).getFirst();
        assertThat(job.getPayload()).isEqualTo(payload);
        transaction.executeWithoutResult(status -> jobs.retryAt(job.getId(), Instant.now().minusSeconds(1)));
    }

    private List<OutboxJob> dueIn(Duration time) {
        return jobs.findDue("LINK_SUMMARY", Instant.now().plus(time), Instant.now(), Limit.of(5));
    }

    /** A page in English, and an AI that answers whichever is asked. */
    private void foreignPages() {
        when(pages.read(any(), any())).thenReturn(ENGLISH);
        when(ai.ask(any(), any(), anyString(), anyInt())).thenAnswer(asked -> JsonMapper.builder().build().readTree(
                asked.<UnaryOperator<String>>getArgument(1).apply("openai").contains("\"lines\"")
                        ? "{\"readable\":true,\"lines\":[\"- 전력을 <덜> 쓴다.\",\"\",\"3월에 나온다.\"]}"
                        : "{\"readable\":true,\"source\":\"News\",\"title\":\"새 카드\",\"summary\":\"전력 줄어듦\"}"));
        clearInvocations(pages, ai);
    }

    private HttpResponse<String> detail(HttpClient client, String post, String address) throws Exception {
        return getJson(client, post + "/link-detail?address=" + URLEncoder.encode(address, StandardCharsets.UTF_8));
    }

    private int details() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM link_details", Integer.class);
    }

    @Test
    void aPostOnXOrThreadsSaysOnlyWhoseItIs() throws Exception {
        when(pages.readJson(any(), any())).thenReturn(Optional.of("{\"author_name\":\"홍길동\",\"html\":\"<p>글 내용은 쓰지 않는다</p>\"}"));
        siteSettings().put(LinkSummarySettings.LIMIT_KEY, 1);
        var writer = member("linksum-writer");
        var x = "https://x.com/linksum/status/20261231";
        var threads = "https://www.threads.com/@linksum.kr/post/DAbc-1_x";
        var post = post(writer, open, "누구 글", x + "?s=20\n" + threads);
        assertThat(page(browser(), post)).satisfies(inOrder(BOX, "X, 홍길동", BOX, "스레드, @linksum.kr"))
                .doesNotContain("link-box-ai", "link-box-title", "글 내용은");
        verify(pages, never()).read(any(), any());
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
        for (var left : Map.of("x.com", x, "twitter.com", x, "threads.com", threads, "threads.net", threads).entrySet()) {
            siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, left.getKey());
            assertThat(page(browser(), post).split(BOX, -1)).as(left.getKey()).hasSize(2);
        }
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "");
        submitForm(writer, post, post + "/link-summary/remove", Map.of("address", threads));
        assertThat(page(writer, post)).contains("X, 홍길동").doesNotContain("스레드, @linksum.kr");
    }

    @Test
    void aSummaryWithoutASourceSaysItsAddress() throws Exception {
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().readTree(
                "{\"readable\":true,\"source\":\"\",\"title\":\"이름 없는 곳\",\"summary\":\"짧은 요약\"}"));
        var post = post(member("linksum-writer"), open, "출처 없음", "https://www.nameless.linksum.example/1");
        assertThat(page(browser(), post)).satisfies(inOrder(BOX, "<span>nameless.linksum.example</span>", "이름 없는 곳"));
    }

    /** An administrator's prompt may say so of politics, say. What the AI writes in place of a summary is not shown. */
    @Test
    void aPageThePromptSaysNotToSummariseShowsItsSourceAndTitle() throws Exception {
        when(pages.read(any(), any())).thenReturn(ENGLISH);
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().readTree(
                "{\"readable\":false,\"skip\":true,\"source\":\"가나신문\",\"title\":\"국회 <본회의> 열림\",\"summary\":\"요약하지 않음\"}"));
        var writer = member("linksum-writer");
        var post = post(writer, open, "정치 기사", link("politics"));
        assertThat(page(browser(), post)).satisfies(inOrder(BOX, "가나신문", "국회 &lt;본회의&gt; 열림"))
                .doesNotContain("link-box-ai", "link-box-text", "요약하지 않음");
        assertThat(detail(browser(), post, link("politics")).statusCode()).as("nothing more to open either").isEqualTo(404);
        verify(ai).ask(any(), argThat(rules -> rules.apply("claude").contains("skip을 true로")), anyString(), anyInt());
        submitForm(writer, post, post + "/link-summary/remove", Map.of("address", link("politics")));
        assertThat(page(writer, post)).doesNotContain(BOX);
    }

    @Test
    void whatAnAiOnceWroteOfAPostOnXIsNotShown() throws Exception {
        var writer = member("linksum-writer");
        var post = post(writer, open, "예전 요약", "https://x.com/linksum/status/20261299");
        jdbcTemplate.update("UPDATE link_summaries SET title = '예전 제목', summary = '예전 내용' WHERE source = 'X, @linksum'");
        assertThat(page(browser(), post)).contains("X, @linksum").doesNotContain("예전 제목", "예전 내용", "link-box-ai");
    }

    @Test
    void aForeignLinkOpensForMoreInKoreanMadeOnce() throws Exception {
        var writer = member("linksum-writer");
        var korean = post(writer, open, "우리말 링크", link("korean"));
        assertThat(page(browser(), korean)).contains(BOX).contains("site-ui/link-box").doesNotContain(MORE);
        assertThat(detail(browser(), korean, link("korean")).statusCode()).isEqualTo(404);

        foreignPages();
        var post = post(writer, open, "해외 링크", link("foreign?a=1&b=2"));
        assertThat(page(browser(), post)).satisfies(inOrder(MORE + link("foreign?a=1&amp;b=2") + "\"",
                "전력 줄어듦", "site-ui/link-box", "data-from=\"" + post + "/link-detail\""));
        verify(ai, times(1)).ask(any(), any(), anyString(), anyInt());

        // Nobody has opened it until a visitor does; from then on it is there for all.
        var first = detail(browser(), post, link("foreign?a=1&b=2"));
        assertThat(JsonPath.<List<String>>read(first.body(), "$.lines")).containsExactly("전력을 <덜> 쓴다.", "3월에 나온다.");
        assertThat(detail(writer, post, link("foreign?a=1&b=2")).body()).isEqualTo(first.body());
        var again = post(member("linksum-reader"), open, "같은 해외 링크", link("foreign?a=1&b=2"));
        var api = "/api/v1" + again.replace("linksum_open/", "linksum_open/articles/");
        assertThat(JsonPath.<List<Boolean>>read(appCall("GET", api, null, null).body(), "$..links[0].more")).containsExactly(true);
        assertThat(appCall("GET", api + "/link-detail?address=" + URLEncoder.encode(link("foreign?a=1&b=2"), StandardCharsets.UTF_8),
                null, null).body()).isEqualTo(first.body());
        var questions = ArgumentCaptor.forClass(String.class);
        verify(ai, times(2)).ask(any(), any(), questions.capture(), anyInt());
        assertThat(questions.getAllValues().getFirst().length()).isLessThan(9_000);
        assertThat(questions.getAllValues().getLast().length()).as("more of the page").isBetween(20_000, 21_000);

        siteSettings().put(LinkSummarySettings.DETAIL_KEY, false);
        assertThat(page(writer, post)).contains(BOX).doesNotContain(MORE);
        assertThat(detail(writer, post, link("foreign?a=1&b=2")).statusCode()).isEqualTo(404);
    }

    @Test
    void onlyWhatThePostShowsIsOpened() throws Exception {
        foreignPages();
        var writer = member("linksum-writer");
        var post = post(writer, open, "해외 링크 둘", link("shown") + "\n" + link("taken-off"));
        var members = post(writer, closed, "회원만 해외", link("shown"));
        submitForm(writer, post, post + "/link-summary/remove", Map.of("address", link("taken-off")));
        clearInvocations(pages, ai);
        assertThat(detail(writer, post, link("elsewhere")).statusCode()).isEqualTo(404);
        assertThat(detail(writer, post, link("taken-off")).statusCode()).isEqualTo(404);
        assertThat(detail(writer, "/boards/linksum_target/" + post.substring(post.lastIndexOf('/') + 1), link("shown")).statusCode()).isEqualTo(404);
        assertThat(detail(browser(), members, link("shown")).statusCode()).isIn(401, 403);
        verify(pages, never()).read(any(), any());
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void aDetailThatCannotBeMadeSaysSo() throws Exception {
        foreignPages();
        var writer = member("linksum-writer");
        var post = post(writer, open, "안 되는 해외 링크", link("fails"));
        int before = details();
        siteSettings().put(LinkSummarySettings.LIMIT_KEY, 1);
        assertThat(detail(writer, post, link("fails")).body()).contains("지금은 정리하지 못했습니다");
        siteSettings().put(LinkSummarySettings.LIMIT_KEY, 300);
        assertThat(details()).as("may be asked again at once").isEqualTo(before);

        reset(pages);
        when(pages.read(any(), any())).thenThrow(new PageReader.NoAnswer("down"));
        for (int press = 0; press < 2; press++) {
            assertThat(detail(writer, post, link("fails")).body()).contains("원문을 읽지 못했습니다", "\"lines\":[]");
        }
        verify(pages, times(1)).read(any(), any());
        jdbcTemplate.update("UPDATE link_details SET tried_at = ? WHERE detail IS NULL", Timestamp.from(Instant.now().minus(Duration.ofDays(2))));
        reset(pages);
        when(pages.read(any(), any())).thenThrow(new PageReader.Withheld(403));
        assertThat(detail(writer, post, link("fails")).body()).contains("원문을 읽지 못했습니다");
        jdbcTemplate.update("UPDATE link_details SET tried_at = ? WHERE detail IS NULL", Timestamp.from(Instant.now().minus(Duration.ofDays(2))));
        reset(pages);
        when(pages.read(any(), any())).thenReturn(ENGLISH);
        assertThat(detail(writer, post, link("fails")).body()).contains("3월에 나온다.");
        assertThat(details()).isEqualTo(before + 1);
    }

    @Test
    void anAuthorTakesASummaryOffTheirOwnPost() throws Exception {
        var writer = member("linksum-writer");
        var reader = member("linksum-reader");
        var post = post(writer, open, "요약 지우기", link("remove?a=1&b=2") + "\n" + link("stay"));
        var other = post(reader, open, "남의 글", link("remove?a=1&b=2"));
        var remove = post + "/link-summary/remove";
        assertThat(page(writer, post)).contains("id=\"link-remove\"", "value=\"" + link("remove?a=1&amp;b=2") + "\"");
        assertThat(page(reader, post)).contains(BOX).doesNotContain("link-box-remove", "id=\"link-remove\"");

        assertThat(submitForm(reader, post, remove, Map.of("address", link("stay"))).statusCode()).isEqualTo(403);
        assertThat(submitForm(writer, post, remove, Map.of("address", link("other"))).statusCode()).isEqualTo(404);
        for (int press = 0; press < 2; press++) {
            assertThat(location(submitForm(writer, post, remove, Map.of("address", link("remove?a=1&b=2"))))).isEqualTo(post);
        }
        assertThat(page(reader, post)).satisfies(inOrder(">" + link("remove?a=1&amp;b=2") + "</a>", ">" + link("stay") + "</a>", BOX));
        assertThat(page(reader, other)).as("the same link elsewhere").contains(BOX);

        var id = Long.parseLong(post.substring(post.lastIndexOf('/') + 1));
        var api = "/api/v1/boards/linksum_open/articles/" + id + "/link-summary?address=" + link("stay");
        assertThat(appCall("DELETE", api, appToken("linksum-reader", PASSWORD), null).statusCode()).isEqualTo(403);
        assertThat(appCall("DELETE", api, null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("DELETE", api, appToken("linksum-writer", PASSWORD), null).body()).contains("\"removed\":true");
        assertThat(page(reader, post)).doesNotContain(BOX);
        assertThat(removals.findByArticleId(id)).hasSize(2);

        submitForm(writer, post, post + "/delete", Map.of());
        assertThat(removals.findByArticleId(id)).isEmpty();
    }

    @Test
    void anyAdministratorTakesAWrongSummaryOffEveryPostForGood() throws Exception {
        foreignPages();
        var writer = member("linksum-writer");
        var address = link("wrong?a=1&b=2");
        var post = post(writer, open, "틀린 요약", address);
        var other = post(member("linksum-reader"), target, "같은 링크의 다른 글", address);
        assertThat(detail(writer, post, address).body()).contains("3월에 나온다.");
        int before = details();
        var remove = post + "/link-summary/remove-everywhere";
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, post)).satisfies(inOrder("form=\"link-summary-off\"", "요약 지우기", "전력 줄어듦", "id=\"link-summary-off\"", remove));
        for (var reader : new HttpClient[]{writer, member("linksum-manager"), browser()}) {
            assertThat(page(reader, post)).contains("전력 줄어듦").doesNotContain("link-summary-off");
        }
        assertThat(submitForm(writer, post, remove, Map.of("address", address)).statusCode()).isEqualTo(403);
        assertThat(submitForm(admin, post, remove, Map.of("address", link("other"))).statusCode()).isEqualTo(404);
        assertThat(page(writer, post)).contains("전력 줄어듦");
        assertThat(page(browser(), "/links")).as("오늘의 링크").contains("wrong?a=1", "전력 줄어듦");

        clearInvocations(pages, ai);
        for (int press = 0; press < 2; press++) {
            assertThat(location(submitForm(admin, post, remove, Map.of("address", address)))).isEqualTo(post);
        }
        assertThat(lastAudit("LINK_SUMMARY_REMOVE")).containsEntry("TARGET_ID", post.substring(post.lastIndexOf('/') + 1))
                .containsEntry("DETAIL", "username=linksum-admin, site=news.linksum.example.com");
        assertThat(details()).isEqualTo(before - 1);
        var again = post(writer, open, "또 올린 링크", address);
        for (var shown : new String[]{post, other, again}) {
            assertThat(page(writer, shown)).as(shown).satisfies(inOrder(BOX, "News", "새 카드"))
                    .doesNotContain("전력 줄어듦", "link-box-ai", "link-box-text", MORE);
        }
        assertThat(page(browser(), "/links")).as("오늘의 링크에는 요약 없이").contains("wrong?a=1");
        assertThat(page(browser(), "/links?state=summary")).as("요약 있는 것만").doesNotContain("wrong?a=1");
        assertThat(detail(writer, post, address).statusCode()).isEqualTo(404);
        verify(pages, never()).read(any(), any());
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }
}
