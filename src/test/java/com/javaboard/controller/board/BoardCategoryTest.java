package com.javaboard.controller.board;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Categories of a board's posts: off unless the board turns them on, optional or required (not for a notice), picked
 * on the first post and followed by its replies, shown and filtered on the list, kept by name in a copy, set up on the
 * admin screen (deleting one keeps its posts) and offered to the app. Usernames start with "cat-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardCategoryTest extends BoardWebTest {

    private static final String BOARDS = "/api/admin/boards";
    private static final String ADMIN = "cat-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private BoardCategoryRepository categories;

    @Autowired
    private ArticleSummaryRepository summaries;

    private BoardGroup group;

    @BeforeAll
    void seed() {
        members(Map.of("cat-writer", "분류쓴이", "cat-other", "분류다른이", "cat-manager", "분류지기"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        group = openGroup("cat_group", "분류 그룹");
    }

    private Board board(String code, CategoryMode mode, String... names) {
        var board = board(group, code, "분류 " + code, true);
        board.changeCategoryMode(mode);
        board = boardRepository.save(board);
        for (int i = 0; i < names.length; i++) {
            categories.save(new BoardCategory(board.getId(), names[i], i));
        }
        return board;
    }

    private long id(Board board, String name) {
        return categories.findOfBoard(board.getId()).stream().filter(category -> category.getName().equals(name))
                .findFirst().orElseThrow().getId();
    }

    private Long categoryOf(long article) {
        return summaries.findById(article).map(ArticleSummary::getCategoryId).orElse(null);
    }

    private static String path(Board board) {
        return "/boards/" + board.getCode();
    }

    private HttpResponse<String> send(HttpClient client, String page, String title, String category) throws Exception {
        var fields = fields(title, "카테고리 본문입니다", false);
        if (category != null) {
            fields.put("extras[category]", category);
        }
        return submitForm(client, page, page, fields);
    }

    private long writeIn(HttpClient client, Board board, String title, String category) throws Exception {
        return postId(send(client, path(board) + "/write", title, category));
    }

    @Test
    void aBoardWithoutCategoriesShowsNothingOfThem() throws Exception {
        var board = board("cat_off", CategoryMode.OFF, "남은 것");
        var writer = member("cat-writer");
        assertThat(page(writer, path(board) + "/write")).doesNotContain("extras[category]");
        long article = writeIn(writer, board, "분류 없는 글", "남은 것");
        assertThat(categoryOf(article)).isNull();
        assertThat(page(writer, path(board) + "?category=" + id(board, "남은 것")))
                .contains("분류 없는 글").doesNotContain("aria-label=\"카테고리\"", "post-category");
    }

    @Test
    void anOptionalCategoryMayBeLeftOutAndTheListIsNarrowedToOne() throws Exception {
        var board = board("cat_opt", CategoryMode.OPTIONAL, "서버", "네트워크");
        long server = id(board, "서버");
        var writer = member("cat-writer");
        assertThat(page(writer, path(board) + "/write")).satisfies(inOrder("카테고리를 고르세요", "서버", "네트워크", "name=\"title\""));
        assertThat(categoryOf(writeIn(writer, board, "분류 안 고른 글", ""))).isNull();
        for (int i = 1; i <= 6; i++) {
            writeIn(writer, board, "서버 글 " + i, "서버");
        }
        long network = writeIn(writer, board, "네트워크 글", "네트워크");
        var refused = send(writer, path(board) + "/write", "없는 분류", "보안");
        assertThat(refused.statusCode()).as("the form again").isEqualTo(200);
        assertThat(refused.body()).contains("카테고리는 목록에서 고르세요.");

        assertThat(page(writer, path(board))).contains("aria-label=\"카테고리\"", "post-category", "네트워크 글");
        assertThat(page(writer, path(board) + "?page=2")).contains("분류 안 고른 글");
        var narrowed = page(writer, path(board) + "?category=" + server);
        assertThat(narrowed).contains("서버 글 6", "서버 글 2", "?page=2&amp;category=" + server)
                .doesNotContain("네트워크 글", "분류 안 고른 글", "서버 글 1<");
        assertThat(page(writer, path(board) + "?category=" + server + "&page=2")).contains("서버 글 1").doesNotContain("서버 글 2");
        assertThat(page(browser(), path(board) + "?category=" + id(board, "네트워크"))).as("the visitors' kept copy too")
                .contains("네트워크 글").doesNotContain("서버 글");
        // Words are searched within the category, and 전체 목록 goes back to it.
        assertThat(page(writer, path(board) + "?category=" + server + "&field=TITLE_CONTENT&q=" + URLEncoder.encode("카테고리", StandardCharsets.UTF_8)))
                .contains("서버 글 6", "검색 결과", path(board) + "?category=" + server + "\"",
                        "name=\"category\" value=\"" + server + "\"").doesNotContain("네트워크 글");
        assertThat(page(writer, path(board) + "?category=999999")).as("unknown: all").contains("네트워크 글");

        var view = page(writer, path(board) + "/" + network + "?category=" + id(board, "네트워크"));
        assertThat(view).contains(path(board) + "?category=" + id(board, "네트워크")).satisfies(inOrder("네트워크 글", "카테고리", "네트워크"));
    }

    @Test
    void aRequiredCategoryIsAskedForExceptOnANotice() throws Exception {
        var board = board("cat_req", CategoryMode.REQUIRED, "서버", "네트워크");
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("cat-manager"));
        grantDefaults("BOARD", board.getId());
        var writer = member("cat-writer");
        for (var category : new String[]{null, "", " "}) {
            var refused = send(writer, path(board) + "/write", "안 고른 글", category);
            assertThat(refused.statusCode()).as("the form again").isEqualTo(200);
            assertThat(refused.body()).contains("카테고리를 고르세요.", "안 고른 글");
        }
        assertThat(page(writer, path(board))).doesNotContain("안 고른 글");
        assertThat(categoryOf(write(member("cat-manager"), board, "분류 없는 공지", "내용", true))).isNull();
        assertThat(categoryOf(writeIn(writer, board, "고른 글", "서버"))).isEqualTo(id(board, "서버"));
    }

    @Test
    void repliesTakeTheCategoryOfTheirFirstPostAndFollowItsChange() throws Exception {
        var board = board("cat_reply", CategoryMode.REQUIRED, "서버", "네트워크");
        var writer = member("cat-writer");
        long article = writeIn(writer, board, "묻는 글", "서버");
        long untouched = writeIn(writer, board, "다른 글", "서버");
        var other = member("cat-other");
        assertThat(page(other, path(board) + "/" + article + "/reply")).doesNotContain("extras[category]");
        long reply = reply(other, board, article, "답하는 글");
        assertThat(categoryOf(reply)).isEqualTo(id(board, "서버"));

        var edit = path(board) + "/" + article + "/edit";
        assertThat(page(writer, edit)).containsPattern(Pattern.compile("<option[^>]*value=\"서버\"[^>]*selected"));
        assertThat(send(writer, edit, "묻는 글", "").body()).contains("카테고리를 고르세요.");
        assertThat(send(writer, edit, "묻는 글", null).statusCode()).as("a form that does not know the field").isEqualTo(302);
        assertThat(categoryOf(article)).isEqualTo(id(board, "서버"));
        assertThat(send(writer, edit, "묻는 글", "네트워크").statusCode()).isEqualTo(302);
        assertThat(List.of(categoryOf(article), categoryOf(reply))).containsOnly(id(board, "네트워크"));
        assertThat(categoryOf(untouched)).isEqualTo(id(board, "서버"));
        // Editing the reply leaves it where the thread is.
        assertThat(send(other, path(board) + "/" + reply + "/edit", "답 고침", "서버").statusCode()).isEqualTo(302);
        assertThat(categoryOf(reply)).isEqualTo(id(board, "네트워크"));
    }

    @Test
    void aMovedPostKeepsItsCategoryWhereTheOtherBoardHasTheSameName() throws Exception {
        var from = board("cat_from", CategoryMode.OPTIONAL, "서버", "여기만");
        var to = board("cat_to", CategoryMode.REQUIRED, "네트워크", "서버");
        for (var board : List.of(from, to)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("cat-manager"));
            grantDefaults("BOARD", board.getId());
        }
        var writer = member("cat-writer");
        var manager = member("cat-manager");
        for (var name : List.of("서버", "여기만")) {
            var copy = path(from) + "/" + writeIn(writer, from, "옮길 글", name) + "/copy";
            long moved = postId(submitForm(manager, copy, copy, Map.of("target", to.getCode(), "move", "true")));
            assertThat(categoryOf(moved)).isEqualTo(name.equals("서버") ? id(to, "서버") : null);
        }
    }

    private String boardJson(String code, String skin, String mode, String categories) {
        return """
                {"groupId":%d,"code":"%s","name":"분류 관리","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT","skin":"%s",
                 "categoryMode":"%s","categories":%s}
                """.formatted(group.getId(), code, skin, mode, categories);
    }

    private HttpResponse<String> admin(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    @Test
    void administratorsAddRenameReorderAndDeleteCategoriesAndPostsStay() throws Exception {
        var created = admin("POST", BOARDS, boardJson("cat_admin", "basic", "REQUIRED", "[{\"name\":\" 서버 \"},{\"name\":\"네트워크\"}]"));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var json = JsonPath.parse(created.body());
        assertThat(json.read("$.categories[*].name", List.class)).containsExactly("서버", "네트워크");
        long boardId = json.read("$.id", Long.class);
        long server = json.read("$.categories[0].id", Long.class);
        long network = json.read("$.categories[1].id", Long.class);
        var board = boardRepository.findById(boardId).orElseThrow();
        var writer = member("cat-writer");
        long kept = writeIn(writer, board, "이름 바뀔 글", "네트워크");
        long left = writeIn(writer, board, "분류 지워질 글", "서버");

        var own = BOARDS + "/" + boardId;
        var changed = admin("PUT", own, boardJson("cat_admin", "basic", "OPTIONAL",
                "[{\"name\":\"보안\"},{\"id\":" + network + ",\"name\":\"통신\"}]"));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(JsonPath.parse(changed.body()).read("$.categories[*].name", List.class)).containsExactly("보안", "통신");
        assertThat(categoryOf(kept)).isEqualTo(network);
        assertThat(categoryOf(left)).as("the post stays without one").isNull();
        assertThat(categories.findById(server)).isEmpty();
        assertThat(page(writer, path(board))).contains("분류 지워질 글", "통신");

        // Another board's category is not taken over by its id, and leaving the list out changes nothing.
        var other = board("cat_foreign", CategoryMode.OPTIONAL, "남의 것");
        assertThat(admin("PUT", own, boardJson("cat_admin", "basic", "OPTIONAL",
                "[{\"id\":" + id(other, "남의 것") + ",\"name\":\"훔친 것\"}]")).statusCode()).isEqualTo(200);
        assertThat(id(other, "남의 것")).isPositive();
        assertThat(admin("PUT", own, boardJson("cat_admin", "basic", "OPTIONAL", "null")).statusCode()).isEqualTo(200);
        assertThat(categories.findOfBoard(boardId)).extracting(BoardCategory::getName).containsExactly("훔친 것");
        assertThat(get(member("cat-writer"), "/boards/cat_admin").statusCode()).isEqualTo(200);
    }

    @Test
    void theAdminScreenRefusesWhatCannotWork() throws Exception {
        assertProblem(admin("POST", BOARDS, boardJson("cat_bad", "basic", "OPTIONAL", "[]")), 400, BOARDS,
                "카테고리를 하나 이상 추가하세요.");
        assertProblem(admin("POST", BOARDS, boardJson("cat_bad", "basic", "OPTIONAL", "[{\"name\":\"NAS\"},{\"name\":\"nas\"}]")),
                400, BOARDS, "같은 이름의 카테고리가 있습니다: nas");
        assertProblem(admin("POST", BOARDS, boardJson("cat_bad", "oneline", "OPTIONAL", "[{\"name\":\"서버\"}]")), 400, BOARDS,
                "이 스킨의 게시판에서는 카테고리를 쓸 수 없습니다.");
        for (var name : List.of("", "가".repeat(31), "줄\\n바꿈")) {
            assertThat(admin("POST", BOARDS, boardJson("cat_bad", "basic", "OPTIONAL", "[{\"name\":\"" + name + "\"}]"))
                    .statusCode()).as(name).isEqualTo(400);
        }
        assertThat(boardRepository.findByCode("cat_bad")).isEmpty();
    }

    @Test
    void theAppOffersTheCategoryAsAFieldAndNarrowsTheList() throws Exception {
        var board = board("cat_app", CategoryMode.REQUIRED, "서버", "네트워크");
        var token = appToken("cat-writer", PASSWORD);
        var api = "/api/v1/boards/cat_app";
        var info = JsonPath.parse(appCall("GET", api, token, null).body());
        assertThat(info.read("$.fields[0].name", String.class)).isEqualTo("category");
        assertThat(info.read("$.fields[0].required", Boolean.class)).isTrue();
        assertThat(info.read("$.fields[0].choices", List.class)).containsExactly("서버", "네트워크");
        assertThat(info.read("$.categories[*].name", List.class)).containsExactly("서버", "네트워크");

        assertThat(appCall("POST", api + "/articles", token, "{\"title\":\"앱 글 없음\",\"content\":\"본문입니다\"}").statusCode())
                .isEqualTo(409);
        for (var name : List.of("서버", "네트워크")) {
            var made = appCall("POST", api + "/articles", token, "{\"title\":\"앱 글 " + name
                    + "\",\"content\":\"본문입니다\",\"extras\":{\"category\":\"" + name + "\"}}");
            assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
        }
        var list = appCall("GET", api + "/articles?category=" + id(board, "서버"), token, null);
        assertThat(list.body()).contains("앱 글 서버", "\"categoryId\":" + id(board, "서버")).doesNotContain("앱 글 네트워크");
    }
}
