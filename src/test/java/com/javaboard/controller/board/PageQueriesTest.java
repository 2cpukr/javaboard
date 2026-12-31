package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pages read what every request needs once, with the kept copies on as in production: the boards and their groups
 * come from memory, a signed-in member's account is read once by the session check (the header and the permission
 * check reuse it), the member's groups once, and a post whose comments fit on one page does not count them. Usernames
 * start with "pageq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s",
        "javaboard.banner.cache-ttl=60s", "javaboard.popup.cache-ttl=60s", "javaboard.site.logo.cache-ttl=60s", "javaboard.admin.keys-cache-ttl=60s",
        "javaboard.member.settings-cache-ttl=60s", "javaboard.presence.count-cache=60s", "javaboard.board.todo-cache-ttl=60s"})
class PageQueriesTest extends BoardWebTest {

    private String post;
    private String votedPost;
    private Board board;

    @Autowired
    private BoardCategoryRepository categories;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("pageq-writer", "쿼리글쓴이", "pageq-second", "쿼리둘째", "pageq-third", "쿼리셋째",
                "pageq-reader", "쿼리독자"));
        board = board(openGroup("pageq_group", "쿼리 그룹"), "pageq_board", "쿼리 게시판", true);
        var writer = member("pageq-writer");
        write(writer, board, "첫 글", "첫 본문");
        post = "/boards/pageq_board/" + write(writer, board, "둘째 글", "둘째 본문");
        submitForm(writer, post, post + "/comments", Map.of("content", "쿼리 댓글"));
    }

    @Test
    void boardsAndTheirGroupsComeFromMemory() throws Exception {
        var visitor = browser();
        for (var path : List.of("/", "/boards/pageq_board", post, "/search?q=%EB%B3%B8%EB%AC%B8")) {
            page(visitor, path);
            var statements = SqlLog.during(() -> page(visitor, path));
            // Neither the board itself (its settings), nor the whole list or the group lookup.
            assertThat(statements).as(path).noneMatch(sql -> sql.contains(" from boards b1_0 "));
            assertThat(statements).as(path).noneMatch(sql -> sql.contains(" order by g1_0.sort_order"));
        }
    }

    /** What an administrator saves on a board shows with the next page, although the board is kept in memory. */
    @Test
    void aChangedBoardIsReadAgainAtOnce() throws Exception {
        var changed = board(groupRepository.findById(board.getGroup().getId()).orElseThrow(), "pageq_kept", "처음 이름", true);
        var visitor = browser();
        assertThat(page(visitor, "/boards/pageq_kept")).contains("처음 이름");
        save(changed, "바뀐 이름", true);
        assertThat(page(visitor, "/boards/pageq_kept")).contains("바뀐 이름").doesNotContain("처음 이름");
        save(changed, "바뀐 이름", false);
        assertThat(get(visitor, "/boards/pageq_kept").statusCode()).as("closed").isEqualTo(404);
        save(changed, "다시 연 이름", true);
        assertThat(page(visitor, "/boards/pageq_kept")).contains("다시 연 이름");
        boardRepository.deleteById(changed.getId());
        assertThat(get(visitor, "/boards/pageq_kept").statusCode()).as("deleted").isEqualTo(404);
    }

    private void save(Board board, String name, boolean active) {
        transactionTemplate.executeWithoutResult(status -> {
            var stored = boardRepository.findById(board.getId()).orElseThrow();
            stored.change(stored.getGroup(), new BoardSettings(name, null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, active,
                    new BoardVoting(false, false, false)));
        });
    }

    /**
     * The board list and the home page cost the same number of statements with more posts by more writers (no query
     * per row for names, icons or comment counts). A signed-in member's pages, so the visitors' kept copy does not
     * answer them.
     */
    @Test
    void theListAndTheHomeCostTheSameWhateverHowManyPostsAndWriters() throws Exception {
        var board = boardRepository.findByCode("pageq_board").orElseThrow();
        var reader = member("pageq-reader");
        var paths = List.of("/", "/boards/pageq_board");
        var before = paths.stream().map(path -> statementCount(reader, path)).toList();
        for (var writer : List.of("pageq-writer", "pageq-second", "pageq-third")) {
            var client = member(writer);
            for (int i = 0; i < 3; i++) {
                var id = write(client, board, writer + " 더 쓴 글 " + i, "더 쓴 본문");
                submitForm(client, "/boards/pageq_board/" + id, "/boards/pageq_board/" + id + "/comments",
                        Map.of("content", "더 쓴 댓글"));
            }
        }
        var after = paths.stream().map(path -> statementCount(reader, path)).toList();
        assertThat(after).as(paths.toString()).isEqualTo(before);
    }

    /**
     * 마이페이지 costs the same with one post, comment and scrap in its boxes and with full ones: a statement for each list,
     * three for the account and one for each line of 내 정보 that has something to look up.
     */
    @Test
    void theMembersFirstPageCostsTheSameHoweverMuchIsInItsBoxes() throws Exception {
        var board = boardRepository.findByCode("pageq_board").orElseThrow();
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE id = ?", board.getId());
        members(Map.of("pageq-mine", "쿼리내것"));
        var client = member("pageq-mine");
        keepOne(client, board);
        var before = statementCount(client, "/my");
        assertThat(before).isLessThanOrEqualTo(12);
        for (int i = 0; i < 5; i++) {
            keepOne(client, board);
        }
        assertThat(statementCount(client, "/my")).isEqualTo(before);
    }

    /** Writes a post, comments on it and scraps it. */
    private void keepOne(java.net.http.HttpClient client, Board board) throws Exception {
        var path = "/boards/pageq_board/" + write(client, board, "내 쿼리 글", "내 본문");
        submitForm(client, path, path + "/comments", Map.of("content", "내 쿼리 댓글"));
        submitForm(client, path, path + "/scrap", Map.of());
    }

    /**
     * Tables production keeps in memory ({@code settings-cache-ttl}), which the tests read every time: a lookup per
     * row there is a memory lookup, not a statement.
     */
    private static final List<String> KEPT_IN_MEMORY = List.of(" from site_settings ", " from member_levels ");

    /** The fewest statements a page ran over a few loads (after a first one), so a background job does not count. */
    private long statementCount(java.net.http.HttpClient client, String path) {
        try {
            page(client, path);
            long fewest = Long.MAX_VALUE;
            for (int i = 0; i < 3; i++) {
                fewest = Math.min(fewest, SqlLog.during(() -> page(client, path)).stream()
                        .filter(sql -> KEPT_IN_MEMORY.stream().noneMatch(sql::contains)).count());
            }
            return fewest;
        } catch (Exception e) {
            throw new IllegalStateException(path, e);
        }
    }

    /** A screen people open most, with the most statements it may run for a visitor and for a signed-in member. */
    private record Budget(String path, int visitor, int member) {
    }

    /**
     * The home page, a board's list and a post, each held to what it runs now ({@code ScreenQueriesTest} lets any screen
     * have 20). A change that needs one more raises the number here, where the review sees it. The visitors' kept pages
     * are off in the tests, so this is what a visitor's page runs when it is not kept. One of a member's on a post is only
     * for a site that has the AI look for advertisements (whether their writing is stopped).
     */
    @Test
    void theHomeAListAndAPostRunNoMoreStatementsThanSetHere() throws Exception {
        var budgets = List.of(new Budget("/", 0, 3), new Budget("/boards/pageq_vote", 3, 6), new Budget(votedPost(), 10, 14));
        var visitor = browser();
        var reader = member("pageq-reader");
        for (var budget : budgets) {
            assertThat(statementCount(visitor, budget.path())).as("visitor " + budget.path()).isLessThanOrEqualTo(budget.visitor());
            assertThat(statementCount(reader, budget.path())).as("member " + budget.path()).isLessThanOrEqualTo(budget.member());
        }
    }

    /** The vote buttons take the post's counts from what the page has read of it. */
    @Test
    void aPostOnABoardWithVotesIsReadOnce() throws Exception {
        // A visitor's page checks the post without its text, then reads the text; a member's reads the whole post at once.
        assertThat(readsOfPost(browser(), votedPost())).as("visitor").isEqualTo(2);
        assertThat(readsOfPost(member("pageq-reader"), votedPost())).as("member").isEqualTo(1);
    }

    /**
     * How often the page reads its own post: found by its board and id, where the posts before and after it go by their
     * place, and the view count alone by the id.
     */
    private long readsOfPost(java.net.http.HttpClient client, String path) throws Exception {
        assertThat(page(client, path)).contains("id=\"votes\"");
        return SqlLog.during(() -> page(client, path)).stream().filter(sql -> sql.contains(" from articles ")
                && sql.contains("_0.board_id=? and ") && sql.contains("_0.id=?") && !sql.contains("order by")).count();
    }

    /** A post with a comment on a board with votes, made once. */
    private String votedPost() throws Exception {
        if (votedPost == null) {
            var group = groupRepository.findById(board.getGroup().getId()).orElseThrow();
            var voting = boardRepository.save(new Board(group, "pageq_vote", new BoardSettings("쿼리 추천", null, 5,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, true, true))));
            var writer = member("pageq-writer");
            votedPost = "/boards/pageq_vote/" + write(writer, voting, "추천받을 글", "추천 본문");
            submitForm(writer, votedPost, votedPost + "/comments", Map.of("content", "추천 댓글"));
        }
        return votedPost;
    }

    /** Where a question's 답변 완료로 button stands is one small read for the board's managers, and none for its author. */
    @Test
    void theManagersButtonOnAQuestionCostsItsAuthorNothing() throws Exception {
        members(Map.of("pageq-answers", "쿼리답변자"));
        var asking = board(groupRepository.findById(board.getGroup().getId()).orElseThrow(), "pageq_ask", "쿼리 문의", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?", asking.getId());
        grantDefaults("BOARD", asking.getId());
        allow("BOARD", asking.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pageq-answers"));
        var asker = member("pageq-writer");
        var manager = member("pageq-answers");
        var question = "/boards/pageq_ask/" + write(asker, asking, "쿼리 문의", "물어봅니다");
        submitForm(manager, question, question + "/comments", Map.of("content", "답변드립니다"));
        var answered = List.of(statementCount(manager, question), statementCount(asker, question));
        submitForm(asker, question, question + "/comments", Map.of("content", "감사합니다"));
        // Unread notifications cost a read of their own (ShownNotifications).
        submitForm(manager, "/notifications", "/notifications/read-all", Map.of());
        assertThat(page(manager, question)).contains("settle-button");
        assertThat(statementCount(manager, question)).as("the manager").isLessThanOrEqualTo(answered.getFirst() + 1);
        assertThat(statementCount(asker, question)).as("the asker").isLessThanOrEqualTo(answered.getLast());
    }

    /** A board's categories are one small read for its list, and none at all while the board does not use them. */
    @Test
    void theCategoriesAreReadOnceAndOnlyOnABoardThatUsesThem() throws Exception {
        var off = boardRepository.findByCode("pageq_board").orElseThrow();
        var on = board(groupRepository.findById(off.getGroup().getId()).orElseThrow(), "pageq_cat", "쿼리 분류", true);
        on.changeCategoryMode(CategoryMode.REQUIRED);
        on = boardRepository.save(on);
        var category = categories.save(new BoardCategory(on.getId(), "쿼리 분류", 0));
        categories.save(new BoardCategory(off.getId(), "안 쓰는 분류", 0));
        var reader = member("pageq-reader");
        assertThat(categoryReads(reader, "/boards/pageq_board")).isZero();
        assertThat(categoryReads(reader, post)).isZero();
        assertThat(categoryReads(reader, "/boards/pageq_cat")).isEqualTo(1);
        assertThat(categoryReads(reader, "/boards/pageq_cat?category=" + category.getId())).isEqualTo(1);
    }

    private long categoryReads(java.net.http.HttpClient client, String path) throws Exception {
        return SqlLog.during(() -> page(client, path)).stream().filter(sql -> sql.contains(" board_categories ")).count();
    }

    /**
     * The numbers in the menu of who looks after a board are counted once for every board and kept: a manager's page runs
     * what another member's does, and shows a new report at once.
     */
    @Test
    void whatWaitsOnTheBoardsCostsAManagersPageNothing() throws Exception {
        var reported = reportedBoard("pageq_todo");
        members(Map.of("pageq-manager", "쿼리지기"));
        allow("BOARD", reported.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pageq-manager"));
        var manager = member("pageq-manager");
        report("pageq-second", reported, write(member("pageq-writer"), reported, "쿼리 신고 글", "본문"));
        assertThat(page(manager, "/")).containsPattern("class=\"board-todo [^>]*>신고 1<");
        assertThat(statementCount(manager, "/")).isEqualTo(statementCount(member("pageq-reader"), "/"));
        report("pageq-second", reported, write(member("pageq-writer"), reported, "쿼리 신고 글 둘", "본문"));
        assertThat(page(manager, "/")).containsPattern("class=\"board-todo [^>]*>신고 2<");
    }

    /** The questions waiting on a board are counted once for its list, the menu and the dashboard, and again after a change. */
    @Test
    void theWaitingQuestionsAreCountedOnceForTheListAndTheMenu() throws Exception {
        var asking = reportedBoard("pageq_waits");
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry' WHERE id = ?", asking.getId());
        members(Map.of("pageq-desk", "쿼리문의지기"));
        allow("BOARD", asking.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pageq-desk"));
        var desk = member("pageq-desk");
        var asker = member("pageq-writer");
        write(asker, asking, "쿼리 문의", "본문");
        var waiting = "(?s)답변 대기 <strong [^>]*>%d</strong>";
        assertThat(page(desk, "/boards/pageq_waits")).containsPattern(waiting.formatted(1));
        assertThat(waitingCounts(desk, "/boards/pageq_waits")).as("kept").isZero();
        write(asker, asking, "쿼리 문의 둘", "본문");
        assertThat(waitingCounts(desk, "/boards/pageq_waits")).as("counted again, once for each board asking").isPositive();
        assertThat(page(desk, "/boards/pageq_waits")).as("a new one shows at once").containsPattern(waiting.formatted(2));
    }

    private long waitingCounts(java.net.http.HttpClient client, String path) throws Exception {
        return SqlLog.during(() -> page(client, path)).stream()
                .filter(sql -> sql.startsWith("select count(") && sql.contains("not exists") && sql.contains("article_comments")).count();
    }

    /** A board's report list costs the same with little reported once and with much reported by several members. */
    @Test
    void theReportListCostsTheSameHoweverMuchWasReported() throws Exception {
        var reported = reportedBoard("pageq_reports");
        members(Map.of("pageq-keeper", "쿼리신고지기"));
        allow("BOARD", reported.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pageq-keeper"));
        var keeper = member("pageq-keeper");
        var path = "/boards/pageq_reports/reports";
        reportedPostWithAComment(reported, List.of("pageq-second"));
        var before = statementCount(keeper, path);
        assertThat(before).isLessThanOrEqualTo(12);
        for (int i = 0; i < 4; i++) {
            reportedPostWithAComment(reported, List.of("pageq-second", "pageq-third", "pageq-reader"));
        }
        assertThat(statementCount(keeper, path)).isEqualTo(before);
    }

    private Board reportedBoard(String code) {
        var reported = boardRepository.save(new Board(groupRepository.findById(board.getGroup().getId()).orElseThrow(), code,
                new BoardSettings(code, null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
        grantDefaults("BOARD", reported.getId());
        return reported;
    }

    private void report(String username, Board on, long article) throws Exception {
        var path = "/boards/" + on.getCode() + "/" + article;
        submitForm(member(username), path, path + "/report", Map.of("reason", "도배"));
    }

    /** A post and a comment under it, each reported by these members. */
    private void reportedPostWithAComment(Board on, List<String> reporters) throws Exception {
        long article = write(member("pageq-writer"), on, "여럿이 신고한 쿼리 글", "본문");
        var path = "/boards/" + on.getCode() + "/" + article;
        submitForm(member("pageq-writer"), path, path + "/comments", Map.of("content", "신고될 쿼리 댓글"));
        long comment = jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, article);
        for (var reporter : reporters) {
            report(reporter, on, article);
            submitForm(member(reporter), path, path + "/comments/" + comment + "/report", Map.of("reason", "도배"));
        }
    }

    @Test
    void aSignedInMembersAccountIsReadOnce() throws Exception {
        var writer = member("pageq-writer");
        for (var path : List.of("/", "/boards/pageq_board", post, "/my/articles")) {
            page(writer, path);
            var statements = SqlLog.during(() -> page(writer, path));
            assertThat(statements).as(path).noneMatch(sql -> sql.contains("u1_0.failed_login_count"));
            assertThat(statements.stream().filter(sql -> sql.contains("password_hash")).count()).as(path).isEqualTo(1);
            assertThat(statements.stream().filter(sql -> sql.contains("user_group_members")).count()).as(path).isEqualTo(1);
            // The header's unread counts and points come with that one read of the member's row.
            assertThat(statements.stream().filter(sql -> sql.contains("unread_notifications")).count()).as(path).isEqualTo(1);
            assertThat(statements.stream().filter(sql -> sql.contains("u1_0.points")).count()).as(path).isEqualTo(1);
        }
    }

    @Test
    void anAppRequestReadsItsAccountOnceWithoutTheWholeRow() throws Exception {
        var token = appToken("pageq-writer", PASSWORD);
        var path = "/api/v1/boards/pageq_board/articles";
        assertThat(appCall("GET", path, token, null).statusCode()).isEqualTo(200);
        var statements = SqlLog.during(() -> appCall("GET", path, token, null));
        assertThat(statements).noneMatch(sql -> sql.contains("u1_0.failed_login_count"));
        assertThat(statements.stream().filter(sql -> sql.contains("password_hash")).count()).isEqualTo(1);
    }

    @Test
    void aPostWhoseCommentsFitOnOnePageDoesNotCountThem() throws Exception {
        var visitor = browser();
        page(visitor, post);
        var statements = SqlLog.during(() -> page(visitor, post));
        assertThat(statements).noneMatch(sql -> sql.startsWith("select count(") && sql.contains("article_comments"));
        // The post's author also wrote the comment: names are read once.
        assertThat(statements.stream().filter(sql -> sql.contains("up1_0.nickname")).count()).isEqualTo(1);
        assertThat(page(visitor, post)).contains("쿼리 댓글");
    }

    /** The posts table is partitioned by board: what finds or changes a thread's posts names the board. */
    @Test
    void aReplyLooksForItsThreadOnItsBoardOnly() throws Exception {
        var writer = member("pageq-writer");
        long parent = Long.parseLong(post.substring(post.lastIndexOf('/') + 1));
        var statements = SqlLog.during(() -> reply(writer, board, parent, "쿼리 답글"));
        var onThread = statements.stream().filter(sql -> sql.contains(" articles ") && sql.contains("thread_no=")).toList();
        assertThat(onThread).isNotEmpty().allMatch(sql -> sql.contains("board_id=?"));
    }
}
