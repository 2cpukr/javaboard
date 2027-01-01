package com.javaboard.controller.market;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.market.MarketBoardSkin;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 중고장터 for members who sell often: a closed post is put up again once, with its pictures and files and at the
 * board's own price and interval (끌어 올리기); 내 글 shows each trade's state and narrows to one; the list narrows to
 * what is on sale; those who commented hear that a trade ended; a message from a name on a post starts with its title.
 * Usernames start with "mks-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MarketSellerTest extends BoardWebTest {

    private static final String LIST = "/boards/mks_market";
    private static final String ADMIN = "mks-admin";

    @Autowired
    private BoardPointSettingsRepository boardPointSettings;

    @Autowired
    private UserGroupRepository userGroups;

    @Autowired
    private UserGroupMemberRepository memberships;

    private Board market;
    /** The members who may put posts up again where a test names them (relistGroup). */
    private long dealers;

    @BeforeAll
    void seed() {
        members(Map.of("mks-shop", "단골가게", "mks-viewer", "단골손님", "mks-counted", "세는판매자",
                "mks-homeshop", "첫화면가게", "mks-homeviewer", "첫화면손님"));
        members(Map.of("mks-seller", "단골판매자", "mks-lister", "목록판매자", "mks-iconed", "그림판매자", "mks-buyer", "단골구매자", "mks-gone", "떠난구매자",
                "mks-other", "단골구경꾼", "mks-manager", "단골지기", "mks-dealer", "단골업자"));
        menuAdmin(ADMIN, PASSWORD);
        var group = userGroups.save(new UserGroup("MKS_DEALERS", "단골 다시올림", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("mks-seller"))).orElseThrow(), group));
        dealers = group.getId();
        market = boardRepository.save(new Board(openGroup("mks_group", "단골 그룹"), "mks_market", new BoardSettings("단골장터",
                null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 2, 100, "txt", false, ImagePosition.BOTTOM, 800, false),
                new BoardEditor(ContentFormat.RICH, 1))));
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", MarketBoardSkin.ID, market.getId());
        grantDefaults("BOARD", market.getId());
        allow("BOARD", market.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("mks-manager"));
        allow("BOARD", market.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
        var rules = new BoardPointSettings(market.getId());
        rules.change(true, -100, 0, 0, 0, 0, 0);
        boardPointSettings.save(rules);
        siteSettings().set("point.enabled", true);
        jdbcTemplate.update("UPDATE users SET points = 10000 WHERE username LIKE 'mks-%'");
    }

    @AfterEach
    void defaults() {
        options(null);
    }

    private void options(String options) {
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE id = ?", options, market.getId());
    }

    private long balance(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private static String post(long id) {
        return LIST + "/" + id;
    }

    private static String relist(long id) {
        return post(id) + "/relist";
    }

    private void status(HttpClient client, long id, String status) throws Exception {
        assertThat(location(submitForm(client, post(id), post(id) + "/market-status", Map.of("status", status)))).isEqualTo(post(id));
    }

    private long comment(HttpClient client, long id) throws Exception {
        var at = location(submitForm(client, post(id), post(id) + "/comments", Map.of("content", "구매 원해요")));
        return Long.parseLong(at.substring(at.indexOf("?c=") + 3).replaceAll("\\D.*", ""));
    }

    private Integer imagesOf(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM editor_images WHERE article_id = ?", Integer.class, article);
    }

    @Test
    void aClosedPostIsPutUpAgainOnceWithItsPicturesAndFiles() throws Exception {
        options("relistGroup=" + dealers);
        var seller = member("mks-seller");
        long image = editorImage(seller, market, png(4, 4));
        long old = postId(submitMultipart(seller, LIST + "/write", LIST + "/write", pictureFields("서버 여러 대 팝니다", image),
                List.of(new Part("files", "사양.txt", "text/plain", "사양".getBytes(StandardCharsets.UTF_8)))));
        status(seller, old, "SOLD");

        assertThat(page(seller, post(old))).contains(relist(old), "끌어 올리기");
        assertThat(page(member("mks-manager"), post(old))).as("the seller's alone").doesNotContain("market-relist");
        assertThat(get(member("mks-manager"), relist(old)).statusCode()).isEqualTo(403);
        assertThat(get(browser(), relist(old)).statusCode()).isEqualTo(302);

        assertThat(page(seller, relist(old))).contains("class=\"form-note bg-slate-50 ", "<span>끌어 올리면 100점을 씁니다.</span>",
                ">끌어 올리기</button>", "서버 여러 대 팝니다", "&quot;id&quot;:" + image, "사양.txt");
        var refused = submitForm(seller, relist(old), relist(old), pictureFields("", image));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("끌어 올리면 100점을 씁니다.", "사양.txt", "action=\"" + relist(old) + "\"");

        long before = balance("mks-seller");
        long again = postId(submitForm(seller, relist(old), relist(old), pictureFields("서버 끌어 올려요", image)));
        assertThat(balance("mks-seller")).isEqualTo(before - 100);
        var shown = page(member("mks-other"), post(again));
        assertThat(shown).contains("서버 끌어 올려요", "판매중", "사양.txt").doesNotContain("/images/" + image + "\"");
        assertThat(imagesOf(again)).as("its own copy").isEqualTo(1);
        assertThat(imagesOf(old)).isEqualTo(1);

        assertThat(page(seller, post(old))).contains("끌어 올린 글 보기", post(again)).doesNotContain("class=\"market-relist ");
        assertThat(get(seller, relist(old)).statusCode()).as("once").isEqualTo(409);

        assertThat(location(submitForm(seller, post(old), post(old) + "/delete", Map.of()))).isEqualTo(LIST + "?deleted");
        assertThat(page(seller, post(again))).contains("사양.txt");
        assertThat(imagesOf(again)).as("the old post's end leaves the copies").isEqualTo(1);
    }

    @Test
    void aFileTakenOffTheFormIsNotCopiedAndTheNewPostsEndOpensTheOldOneAgain() throws Exception {
        options("relistGroup=" + dealers);
        var seller = member("mks-seller");
        long old = postId(submitMultipart(seller, LIST + "/write", LIST + "/write", fields("케이블 팝니다", "길이 여러 가지", false),
                List.of(new Part("files", "길이.txt", "text/plain", "1m".getBytes(StandardCharsets.UTF_8)))));
        status(seller, old, "UNSOLD");
        long file = jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?", Long.class, old);
        var fields = fields("케이블 다시", "길이 여러 가지", false);
        fields.put("removeFiles", String.valueOf(file));
        long again = postId(submitForm(seller, relist(old), relist(old), fields));
        assertThat(jdbcTemplate.queryForList("SELECT id FROM article_attachments WHERE article_id = ?", again)).isEmpty();
        assertThat(jdbcTemplate.queryForList("SELECT id FROM article_attachments WHERE article_id = ?", old))
                .as("the old post keeps its file").hasSize(1);

        submitForm(seller, post(again), post(again) + "/delete", Map.of());
        assertThat(page(seller, post(old))).contains(relist(old));
    }

    @Test
    void theBoardSetsThePriceAndTheIntervalOfPuttingUpAgain() throws Exception {
        var seller = member("mks-seller");
        long old = write(seller, market, "모니터 팝니다", "24인치 두 대");
        status(seller, old, "UNSOLD");
        options("relistPercent=30\nrelistDays=7\nrelistGroup=" + dealers);
        assertThat(page(seller, post(old))).contains("부터 끌어 올릴 수 있습니다.").doesNotContain(relist(old));
        assertThat(get(seller, relist(old)).body()).contains("부터 끌어 올릴 수 있습니다.");

        jdbcTemplate.update("UPDATE articles SET created_at = created_at - INTERVAL '8' DAY WHERE id = ?", old);
        assertThat(page(seller, relist(old))).contains("끌어 올리면 30점을 씁니다.");
        long before = balance("mks-seller");
        long again = postId(submitForm(seller, relist(old), relist(old), fields("모니터 또 팝니다", "24인치 두 대", false)));
        assertThat(balance("mks-seller")).isEqualTo(before - 30);
        status(seller, again, "SOLD");
        assertThat(balance("mks-seller")).as("nothing back for those who may put up again").isEqualTo(before - 30);

        options("relistPercent=0\nrelistGroup=" + dealers);
        assertThat(page(seller, relist(again))).contains(">끌어 올리기</button>").doesNotContain("form-note", "점을 씁니다");
    }

    @Test
    void theBoardsGroupAlonePutsUpAgainAndAPostOnSaleClosesWithIt() throws Exception {
        var sellers = userGroups.save(new UserGroup("MKS_SELLERS", "단골 판매자들", null));
        long group = sellers.getId();
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("mks-dealer"))).orElseThrow(), sellers));
        options("relistGroup=" + group);
        var dealer = member("mks-dealer");
        var other = member("mks-seller");
        long theirs = write(other, market, "보통 회원의 글", "내용");
        status(other, theirs, "SOLD");
        assertThat(page(other, post(theirs))).doesNotContain(relist(theirs));
        assertThat(page(other, "/my/articles?board=" + market.getId())).doesNotContain(relist(theirs));
        assertThat(get(other, relist(theirs)).statusCode()).as("not in the group").isEqualTo(403);

        long first = write(dealer, market, "판매중인 공유기", "다섯 대");
        var buyer = member("mks-buyer");
        comment(buyer, first);
        assertThat(page(dealer, post(first))).contains(relist(first), "market-sold").doesNotContain("seller-counts", ">판매자<");
        assertThat(get(buyer, post(first) + "/seller-counts").statusCode()).as("of the seller group").isEqualTo(404);
        assertThat(page(buyer, post(write(other, market, "보통 회원의 새 글", "내용")))).contains("/seller-counts");
        assertThat(page(dealer, "/my/articles?board=" + market.getId())).contains(relist(first));
        assertThat(page(dealer, relist(first))).contains(">끌어 올리면 지난 글은 닫히고 되돌릴 수 없습니다. 끌어 올리면 100점을 씁니다.</span>");
        long before = balance("mks-dealer");
        long second = postId(submitForm(dealer, relist(first), relist(first), fields("판매중인 공유기", "네 대", false)));
        assertThat(balance("mks-dealer")).as("paid, nothing back").isEqualTo(before - 100);
        assertThat(lastAudit("MARKET_STATUS_CHANGE")).extractingByKey("DETAIL").asString()
                .endsWith("from=SELLING, status=RELISTED");
        assertThat(told(first)).as("nothing was sold").isEmpty();

        assertThat(page(buyer, post(first))).contains("다섯 대", "끌어 올림", "끌어 올린 글 보기", post(second));
        var refused = get(member("mks-other"), post(first));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("끌어 올려서 닫힌 글입니다.").doesNotContain("다섯 대");
        assertThat(page(member("mks-other"), LIST + "?state=selling")).contains(post(second)).doesNotContain(post(first) + "\"");
        assertThat(page(dealer, post(first))).doesNotContain(relist(first));
        assertThat(submitForm(dealer, post(first), post(first) + "/market-status", Map.of("status", "SELLING")).statusCode())
                .isEqualTo(302);
        assertThat(jdbcTemplate.queryForObject("SELECT extra_1 FROM articles WHERE id = ?", String.class, first))
                .as("not back beside the new one").isEqualTo("RELISTED");
        assertThat(get(dealer, relist(first)).statusCode()).as("once").isEqualTo(409);

        long third = postId(submitForm(dealer, relist(second), relist(second), fields("판매중인 공유기", "세 대", false)));
        assertThat(page(buyer, post(first))).as("the newest one").contains(post(third)).doesNotContain(post(second) + "\"");

        before = balance("mks-dealer");
        long ended = write(dealer, market, "끝낼 공유기", "한 대");
        assertThat(page(dealer, post(ended))).doesNotContain("점을 돌려받습니다");
        status(dealer, ended, "SOLD");
        assertThat(balance("mks-dealer")).as("the same price, nothing back for a dealer").isEqualTo(before - 100);
    }

    @Test
    void aMembersCheckButtonsOverTheListAreKeptAndLeaveOutTheSellersPosts() throws Exception {
        var sellers = userGroups.save(new UserGroup("MKS_SHOPS", "단골 가게들", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("mks-shop"))).orElseThrow(), sellers));
        options("relistGroup=" + sellers.getId());
        write(member("mks-shop"), market, "가게의 모니터", "열 대");
        var seller = member("mks-seller");
        write(seller, market, "개인의 모니터", "한 대");
        status(seller, write(seller, market, "잠시 멈춘 모니터", "한 대"), "HOLD");
        var viewer = member("mks-viewer");
        var choice = LIST + "/list-choice";

        assertThat(page(viewer, LIST)).satisfies(inOrder("일반판매", "판매중만")).contains("가게의 모니터", "개인의 모니터");
        assertThat(location(submitForm(viewer, LIST, choice, Map.of("general", "true", "q", "모니터", "field", "TITLE"))))
                .as("back to the search").startsWith(LIST + "?field=TITLE&q=");
        assertThat(page(viewer, LIST)).as("without anything in the address").contains("개인의 모니터", "잠시 멈춘 모니터", "aria-pressed=\"true\"")
                .doesNotContain("가게의 모니터");
        assertThat(page(viewer, LIST + "?field=TITLE&q=모니터")).contains("개인의 모니터").doesNotContain("가게의 모니터");
        assertThat(page(member("mks-viewer"), LIST)).as("signed in elsewhere").doesNotContain("가게의 모니터");
        assertThat(page(member("mks-other"), LIST)).as("another member").contains("가게의 모니터");

        submitForm(viewer, LIST, choice, Map.of("general", "true", "state", "selling"));
        assertThat(page(viewer, LIST)).contains("개인의 모니터").doesNotContain("가게의 모니터", "잠시 멈춘 모니터");
        submitForm(viewer, LIST, choice, Map.of("state", "nothing"));
        assertThat(page(viewer, LIST)).contains("가게의 모니터", "잠시 멈춘 모니터");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM board_list_choices WHERE user_id = ?", Integer.class,
                Long.valueOf(userId("mks-viewer")))).as("nothing on, nothing kept").isZero();

        assertThat(page(browser(), LIST)).contains("general=true", "가게의 모니터");
        assertThat(page(browser(), LIST + "?general=true")).contains("개인의 모니터").doesNotContain("가게의 모니터");
        assertThat(page(browser(), LIST + "?general=true&q=모니터&field=TITLE")).contains("name=\"general\" value=\"true\"")
                .doesNotContain("가게의 모니터");

        submitForm(viewer, LIST, choice, Map.of("general", "true"));
        options(null);
        assertThat(page(viewer, LIST)).as("a board without a group").contains("가게의 모니터").doesNotContain("일반판매");
        jdbcTemplate.update("DELETE FROM board_list_choices WHERE user_id = ?", Long.valueOf(userId("mks-viewer")));
    }

    /** The home page, its box of the board, 최근 게시글 and the app's follow "일반판매", for who left it on alone. */
    @Test
    void theNewestPostsFollowTheMembersGeneralChoice() throws Exception {
        var sellers = userGroups.save(new UserGroup("MKS_HOME", "단골 첫 화면 가게", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("mks-homeshop"))).orElseThrow(), sellers));
        options("relistGroup=" + sellers.getId());
        write(member("mks-seller"), market, "개인의 첫화면 키보드", "한 대");
        for (int i = 1; i <= 21; i++) {
            write(member("mks-homeshop"), market, "가게의 첫화면 키보드 " + i, "열 대");
        }
        write(member("mks-manager"), market, "첫화면 장터 공지", "꼭 읽어 주세요", true);
        var viewer = member("mks-homeviewer");
        assertThat(page(viewer, "/")).contains("가게의 첫화면 키보드 21").doesNotContain("개인의 첫화면 키보드");
        assertThat(page(viewer, "/recent")).contains("가게의 첫화면 키보드 21").doesNotContain("개인의 첫화면 키보드");

        submitForm(viewer, LIST, LIST + "/list-choice", Map.of("general", "true"));
        var token = appToken("mks-homeviewer", PASSWORD);
        for (var shown : List.of(page(viewer, "/"), page(viewer, "/recent"), appCall("GET", "/api/v1/home", token, null).body(),
                appCall("GET", "/api/v1/recent", token, null).body())) {
            assertThat(shown).as("at once, others' posts in the freed rows, notices too")
                    .contains("개인의 첫화면 키보드", "첫화면 장터 공지").doesNotContain("가게의 첫화면 키보드");
        }
        int pages = JsonPath.read(appCall("GET", "/api/v1/recent", token, null).body(), "$.totalPages");
        assertThat((String) JsonPath.read(appCall("GET", "/api/v1/recent?page=" + pages, token, null).body(), "$.rows[0].boardCode"))
                .as("no empty page at the end").isNotBlank();
        assertThat(page(viewer, "/recent?page=9999")).contains("class=\"article-row\"").doesNotContain("가게의 첫화면 키보드");

        // A post the AI closed as an advertisement is left out of the narrowed lists too (AiHeld).
        long closed = write(member("mks-seller"), market, "개인의 첫화면 광고", "본문");
        jdbcTemplate.update("INSERT INTO board_reports (board_id, article_id, target_type, target_id, target_summary, created_at, status, by_ai, holds_post) "
                + "VALUES (?, ?, 'ARTICLE', ?, '광고', CURRENT_TIMESTAMP, 'OPEN', TRUE, TRUE)", market.getId(), closed, closed);
        assertThat(page(viewer, "/") + page(viewer, "/recent")).contains("개인의 첫화면 키보드").doesNotContain("개인의 첫화면 광고");

        assertThat(page(browser(), "/")).as("a visitor").contains("가게의 첫화면 키보드 21");
        assertThat(page(member("mks-other"), "/recent")).as("another member").contains("가게의 첫화면 키보드 21");
        options(null);
        assertThat(page(viewer, "/recent")).as("a board without a group").contains("가게의 첫화면 키보드 21");
    }

    /** One press of the "i" tells what the seller posted here since the board became a market, an item put up again once. */
    @Test
    void theSellersCountsAreAskedForOnThePost() throws Exception {
        var seller = member("mks-counted");
        long before = write(seller, market, "장터가 되기 전의 글", "내용");
        jdbcTemplate.update("UPDATE articles SET extra_1 = NULL WHERE id = ?", before);
        long open = write(seller, market, "판매중인 글", "내용");
        long sold = write(seller, market, "팔린 글", "내용");
        long held = write(seller, market, "보류한 글", "내용");
        long unsold = write(seller, market, "못 판 글", "내용");
        long notice = write(seller, market, "공지가 된 글", "내용");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", notice);
        status(seller, sold, "SOLD");
        status(seller, held, "HOLD");
        status(seller, unsold, "UNSOLD");
        assertThat(counts(open)).isEqualTo("판매 4 완료 1 보류 1 미판매 1");
        long again = write(seller, market, "못 판 글 다시", "내용");
        jdbcTemplate.update("UPDATE articles SET extra_2 = ? WHERE id = ?", String.valueOf(again), unsold);
        assertThat(counts(open)).as("put up again: once").isEqualTo("판매 4 완료 1 보류 1 미판매 0");
        jdbcTemplate.update("UPDATE articles SET extra_2 = NULL WHERE id = ?", unsold);

        for (long gone : List.of(sold, unsold, held, before, notice)) {
            submitForm(seller, post(open), post(gone) + "/delete", Map.of());
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE author_id = ?", Integer.class,
                Long.valueOf(userId("mks-counted")))).isEqualTo(2);
        assertThat(counts(open)).as("deleted by the seller: still counted").isEqualTo("판매 5 완료 1 보류 0 미판매 1");
        submitForm(member("mks-manager"), post(open), post(again) + "/delete", Map.of());
        assertThat(counts(open)).as("taken away by a manager: not a sale").isEqualTo("판매 4 완료 1 보류 0 미판매 1");
        sold = write(seller, market, "또 팔린 글", "내용");
        status(seller, sold, "SOLD");

        assertThat(page(browser(), post(open))).as("counted only when asked for").contains("data-fold-src=\"" + post(open) + "/seller-counts\"")
                .doesNotContain("market-counts-note");
        assertThat(get(member("mks-other"), post(sold) + "/seller-counts").statusCode()).as("a closed trade").isEqualTo(403);
    }

    private String counts(long id) throws Exception {
        return page(browser(), post(id) + "/seller-counts").replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").replaceAll(" 이 게시판에.*", "").strip();
    }

    @Test
    void theRulesBesideTheStatusFitWhoeverLooks() throws Exception {
        var seller = member("mks-seller");
        long id = write(seller, market, "규칙을 볼 노트북", "한 대");
        assertThat(page(seller, post(id))).satisfies(inOrder("market-status", "market-sold", "장터 규칙 설명", "거래 중이면 보류로", "되돌릴 수 없습니다.",
                "낸 포인트의 20%를 돌려받습니다."));
        options("relistGroup=" + dealers);
        assertThat(page(seller, post(id))).contains("끝나거나 글을 지워도 돌려받지 않습니다.").doesNotContain("를 돌려받습니다.");
        options(null);
        var buyer = member("mks-other");
        assertThat(page(buyer, post(id))).contains("글쓴이, 댓글을 단 회원, 관리자만 볼 수 있습니다.", "거래가 끝날 때 알림을 받습니다.")
                .contains("마음에 들지 않는 판매자는 이름을 눌러 차단할 수 있습니다.").doesNotContain("거래 중이면 보류로");
        assertThat(page(browser(), post(id))).as("a visitor blocks no one").contains("거래가 끝날 때 알림을 받습니다.")
                .doesNotContain("차단할 수 있습니다");
        siteSettings().put("block.enabled", "false");
        assertThat(page(buyer, post(id))).as("blocking turned off").contains("거래가 끝날 때 알림을 받습니다.")
                .doesNotContain("차단할 수 있습니다");
    }

    @Test
    void theGroupIsPickedInTheSkinSettingsAndThenIsNotDeleted() throws Exception {
        var path = "/api/admin/boards/" + market.getId() + "/skin-options";
        long group = userGroups.save(new UserGroup("MKS_PICKED", "고른 그룹", null)).getId();
        assertThat(sendJson("GET", path, ADMIN, PASSWORD, "").body())
                .contains("\"없음\"", "고른 그룹", "\"value\":" + group, "refundPercent");
        var values = "{\"values\":{\"refundPercent\":20,\"relistPercent\":100,\"relistDays\":0,\"relistGroup\":%d}}";
        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, values.formatted(999_999)).body())
                .contains("끌어 올릴 수 있는 회원그룹을(를) 고르세요.");
        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, values.formatted(group)).statusCode()).isEqualTo(200);
        var groupPath = "/api/admin/member-groups/" + group;
        var refused = sendJson("DELETE", groupPath, ADMIN, PASSWORD, "");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("단골장터", "그 설정을 먼저 바꾸세요.");
        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, values.formatted(0)).statusCode()).isEqualTo(200);
        assertThat(sendJson("DELETE", groupPath, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
    }

    @Test
    void withoutAGroupNobodyPutsUpAgain() throws Exception {
        var seller = member("mks-seller");
        long old = write(seller, market, "팔린 스위치", "한 대");
        status(seller, old, "SOLD");
        assertThat(page(seller, post(old))).doesNotContain(relist(old));
        assertThat(get(seller, relist(old)).statusCode()).isEqualTo(403);
    }

    @Test
    void theListAndMyPostsNarrowToATradesState() throws Exception {
        var seller = member("mks-lister");
        long selling = write(seller, market, "파는중인 랜카드", "두 장 있음");
        long held = write(seller, market, "보류된 랜카드", "두 장 있음");
        long back = write(seller, market, "도로 파는 랜카드", "두 장 있음");
        long sold = write(seller, market, "다 팔린 랜카드", "두 장 있음");
        status(seller, held, "HOLD");
        status(seller, back, "HOLD");
        status(seller, back, "SELLING");
        status(seller, sold, "SOLD");
        long notice = write(member("mks-manager"), market, "장터 이용 안내", "꼭 읽어 주세요", true);

        var other = member("mks-other");
        assertThat(page(browser(), LIST)).as("a visitor's is a link").satisfies(inOrder("state=selling", "판매중만", "보류된 랜카드"))
                .doesNotContain("일반판매");
        var open = page(other, LIST + "?state=selling");
        assertThat(open).contains("파는중인 랜카드", "도로 파는 랜카드", "name=\"state\" value=\"selling\"")
                .doesNotContain("보류된 랜카드", "다 팔린 랜카드");
        assertThat(open).as("notices stay above").contains("장터 이용 안내", post(notice));
        assertThat(page(browser(), LIST + "?state=selling")).contains("href=\"" + LIST + "\" rel=\"nofollow\"").doesNotContain("보류된 랜카드");
        assertThat(page(other, LIST + "?state=selling&field=TITLE&q=랜카드")).contains("파는중인", "도로 파는")
                .doesNotContain("보류된");
        assertThat(page(other, LIST + "?state=nothing")).as("one it does not have").contains("보류된 랜카드");
        assertThat(page(other, post(selling) + "?state=selling")).contains("파는중인 랜카드").doesNotContain("보류된 랜카드");

        var mine = "/my/articles?board=" + market.getId();
        assertThat(page(seller, mine)).contains("판매중 2", "보류 1", "끝남 1", "data-tone=\"PAUSED\"")
                .doesNotContain(relist(sold));
        assertThat(page(seller, "/my/articles")).as("every board").contains("activity-state").doesNotContain("끝남 1");
        assertThat(page(seller, mine + "&state=selling")).as("newest first")
                .satisfies(inOrder("도로 파는 랜카드", "파는중인 랜카드")).doesNotContain("보류된 랜카드");
        assertThat(page(seller, mine + "&state=closed")).contains("다 팔린 랜카드").doesNotContain("파는중인 랜카드");
        assertThat(page(seller, mine + "&state=nothing")).contains("다 팔린 랜카드", "파는중인 랜카드");
    }

    @Test
    void thoseWhoCommentedHearThatTheTradeEndedAndOthersReadThatItIsOver() throws Exception {
        var seller = member("mks-seller");
        long id = write(seller, market, "하드디스크 팝니다", "네 개 있음");
        var buyer = member("mks-buyer");
        comment(buyer, id);
        comment(buyer, id);
        comment(seller, id);
        var gone = member("mks-gone");
        long taken = comment(gone, id);
        submitForm(gone, post(id), post(id) + "/comments/" + taken + "/delete", Map.of());
        status(seller, id, "HOLD");
        assertThat(told(id)).as("only an end").isEmpty();
        status(seller, id, "SOLD");
        assertThat(told(id)).containsExactly(Long.valueOf(userId("mks-buyer")));
        assertThat(page(buyer, "/notifications")).contains("단골판매자", "님이 거래를 마쳤습니다.", "하드디스크 팝니다", "완료");

        var refused = get(member("mks-other"), post(id));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("거래가 끝난 글입니다. (완료)", "단골장터 목록으로").doesNotContain("비밀글입니다", "네 개 있음");
        assertThat(get(browser(), post(id)).body()).contains("거래가 끝난 글입니다. (완료)", "로그인");
        assertThat(getJson(browser(), post(id) + "?refusal").body()).as("told on the list it is pressed in")
                .contains("거래가 끝난 글입니다. (완료)");
    }

    private List<Long> told(long article) {
        return jdbcTemplate.queryForList("SELECT user_id FROM notifications WHERE notification_type = 'TRADE_CLOSED' "
                + "AND target_id = ?", Long.class, article);
    }

    /** An icon can be copied, a nickname cannot: a 중고장터 shows both, in its list, on a post and its comments; other boards the icon alone. */
    @Test
    void aNicknameStandsBesideItsIconWhereMembersTrade() throws Exception {
        var seller = member("mks-iconed");
        var other = member("mks-other");
        long trade = write(seller, market, "아이콘 있는 판매 글", "본문");
        comment(seller, trade);
        var plain = board(openGroup("mks_plain_group", "단골 잡담 그룹"), "mks_plain", "단골 잡담", true);
        long talk = write(seller, plain, "아이콘 있는 잡담 글", "본문");
        var icon = "0f0f0f0f0f0f0f0f0f0f0f0f0f0f0f0f.png";
        jdbcTemplate.update("UPDATE user_profiles SET icon_file = ? WHERE user_id = ?", icon, userId("mks-iconed"));
        try {
            var both = java.util.regex.Pattern.compile("srcset=\"/level-icons/" + icon + " 2x\" alt=\"\"[^>]*><span[^>]*>그림판매자</span>");
            for (var reader : List.of(other, browser())) {
                assertThat(page(reader, LIST)).containsPattern(both).contains("with-icon-names");
                assertThat(both.matcher(page(reader, post(trade))).results().count()).as("the post and its comment").isGreaterThanOrEqualTo(2);
                assertThat(page(reader, "/boards/mks_plain")).contains("/level-icons/" + icon + " 2x\" alt=\"그림판매자\"")
                        .doesNotContainPattern(both).doesNotContain("with-icon-names");
                assertThat(page(reader, "/boards/mks_plain/" + talk)).doesNotContain(">그림판매자</span>");
                // Every board's posts in one narrow list: there the nickname alone stands for the icon.
                assertThat(page(reader, "/recent")).containsPattern("(?s)" + "/boards/mks_market/" + trade + "\"(?:(?!</li>).)*>그림판매자</span>");
            }
        } finally {
            jdbcTemplate.update("UPDATE user_profiles SET icon_file = NULL WHERE user_id = ?", userId("mks-iconed"));
        }
    }

    @Test
    void aMessageFromANameOnAPostStartsWithItsTitle() throws Exception {
        long id = write(member("mks-seller"), market, "그래픽카드 & 램 팝니다", "각각 하나");
        var buyer = member("mks-buyer");
        var about = "/message?board=mks_market&amp;post=" + id;
        assertThat(page(buyer, post(id))).contains(about);
        assertThat(page(buyer, LIST)).contains(about);
        assertThat(messageForm(buyer, id)).contains("그래픽카드 &amp; 램 팝니다", "단골판매자");

        status(member("mks-seller"), id, "SOLD");
        assertThat(messageForm(buyer, id)).as("a post not open to the writer").doesNotContain("그래픽카드");
    }

    private String messageForm(HttpClient client, long post) throws Exception {
        var key = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'mks-seller'", String.class);
        var form = location(get(client, "/members/" + key + "/message?board=mks_market&post=" + post));
        return page(client, form.substring(form.indexOf("/messages/")));
    }
}
