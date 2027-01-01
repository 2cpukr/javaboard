package com.javaboard.controller.admin.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.DatabaseUserDetailsService;
import com.javaboard.service.acl.MemberAclService;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Board groups and boards on the admin screens, and how their permissions reach the member ACL: a new group starts
 * usable (everyone reads, members write, reply and comment), a board follows its group until it has rules of its
 * own, and deleting either drops its rules.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardAdminTest extends WebIntegrationTest {

    private static final String GROUPS = "/api/admin/board-groups";
    private static final String BOARDS = "/api/admin/boards";
    private static final String PASSWORD = "Board!pass1";
    private static final String ADMIN = "board-admin";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MemberAclService acl;

    @Autowired
    private DatabaseUserDetailsService userDetailsService;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private BoardGroupRepository boardGroupRepository;

    @BeforeAll
    void seed() {
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(ADMIN, hash)), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("board-no-menu", hash)), AdminRole.ADMIN));
        var vip = groupRepository.save(new UserGroup("BOARD_VIP", "게시판VIP", null));
        membershipRepository.save(new UserGroupMember(userRepository.save(new User("board-vip", hash)), vip));
        userRepository.save(new User("board-member", hash));
    }

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    private long createGroup(String code, String name) throws Exception {
        var response = call("POST", GROUPS, "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private long createBoard(long groupId, String code) throws Exception {
        var response = call("POST", BOARDS, board(groupId, code, 20, "SHOW_TEXT"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private static String board(long groupId, String code, int pageRows, String display) {
        return """
                {"groupId":%d,"code":"%s","name":"게시판 %s","description":" ","pageRows":%d,
                 "deletedCommentDisplay":"%s"}
                """.formatted(groupId, code, code, pageRows, display);
    }

    /** The two sizes go by the site's limit of one file as it is now; one kept from before the limit went down stays. */
    @Test
    void aFileSizeOverTheSitesLimitIsRefusedUnlessItStaysAsItWas() throws Exception {
        siteSettings().set("attachment.max_file_mb", 30);
        long group = createGroup("size_group", "크기 그룹");
        long id = createBoard(group, "size_board");
        var path = BOARDS + "/" + id;
        assertThat(call("PUT", path, sizes(group, 30, 30)).statusCode()).isEqualTo(200);
        var refused = call("PUT", path, sizes(group, 30, 500));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(JsonPath.<List<String>>read(refused.body(), "$.errors.editorImageMaxMb"))
                .containsExactly("편집기 사진 크기는 1~30MB여야 합니다. 더 크게 하려면 사이트 설정의 첨부·이미지에서 '파일 1개'를 먼저 늘리세요.");

        siteSettings().set("attachment.max_file_mb", 2);
        assertThat(call("PUT", path, sizes(group, 30, 30)).statusCode()).isEqualTo(200);
        var larger = call("PUT", path, sizes(group, 29, 30));
        assertThat(larger.statusCode()).isEqualTo(400);
        assertThat(JsonPath.<List<String>>read(larger.body(), "$.errors.attachmentMaxMb").getFirst()).contains("1~2MB");
        // A new board's own default (5MB) is no one's choice.
        createBoard(group, "size_new");

        siteSettings().set("attachment.max_file_mb", 100);
        assertThat(JsonPath.<List<String>>read(call("PUT", path, sizes(group, 101, 30)).body(), "$.errors.attachmentMaxMb"))
                .containsExactly("파일 크기는 1~100MB여야 합니다.");
    }

    private static String sizes(long groupId, int fileMb, int pictureMb) {
        return """
                {"groupId":%d,"code":"size_board","name":"크기","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT",
                 "attachmentMaxMb":%d,"editorImageMaxMb":%d}
                """.formatted(groupId, fileMb, pictureMb);
    }

    /** What the board keeps itself, chosen when it is made and when it is changed: each comes back as it was sent. */
    @Test
    void theBoardsOwnChoicesAreKeptWhenMadeAndWhenChanged() throws Exception {
        long group = createGroup("choice_group", "선택 그룹");
        var sent = new LinkedHashMap<String, Boolean>();
        // Neighbours differ, so one value stored in another's place shows.
        sent.put("showGlobalNotices", false);
        sent.put("useGiveaway", true);
        sent.put("listUnderPost", false);
        sent.put("photoFilter", true);
        sent.put("commentPhotos", false);
        sent.put("commentVideos", true);
        sent.put("useCollection", true);
        sent.put("findAds", false);
        var made = call("POST", BOARDS, withChoices(group, sent));
        assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
        assertThat(choices(made.body(), sent.keySet())).isEqualTo(sent);

        sent.replaceAll((name, chosen) -> !chosen);
        var changed = call("PUT", BOARDS + "/" + JsonPath.parse(made.body()).read("$.id", Long.class), withChoices(group, sent));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(choices(changed.body(), sent.keySet())).isEqualTo(sent);
    }

    private static String withChoices(long group, Map<String, Boolean> choices) {
        return board(group, "choice_board", 20, "SHOW_TEXT").strip().replaceFirst("}$", "") + choices.entrySet().stream()
                .map(choice -> ",\"" + choice.getKey() + "\":" + choice.getValue()).collect(Collectors.joining()) + "}";
    }

    private static Map<String, Boolean> choices(String body, Set<String> names) {
        var json = JsonPath.parse(body);
        return names.stream().collect(Collectors.toMap(name -> name, name -> json.read("$." + name, Boolean.class)));
    }

    private boolean can(String username, String type, long id, AclPermission permission) {
        var authentication = username == null ? null : signedIn(username);
        return acl.hasPermission(authentication, type, String.valueOf(id), permission);
    }

    private UsernamePasswordAuthenticationToken signedIn(String username) {
        var principal = userDetailsService.loadUserByUsername(username);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    private List<Map<String, Object>> rules(String type, long id) {
        return jdbcTemplate.queryForList("SELECT subject_type, subject_key, action FROM acl_policies "
                + "WHERE resource_type = ? AND resource_key = ? ORDER BY subject_type, action", type, String.valueOf(id));
    }

    @Test
    void aNewGroupStartsUsableAndCanBeChangedAndDeleted() throws Exception {
        var response = call("POST", GROUPS, "{\"code\":\" Community \",\"name\":\" 커뮤니티 \"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        long id = json.read("$.id", Long.class);
        assertThat(json.read("$.code", String.class)).isEqualTo("community");
        assertThat(json.read("$.name", String.class)).isEqualTo("커뮤니티");
        assertThat(json.read("$.active", Boolean.class)).isTrue();
        assertThat(lastAudit("BOARD_GROUP_CREATE")).containsEntry("target_id", String.valueOf(id))
                .containsEntry("path", GROUPS);
        assertThat(lastAudit("ACL_UPDATE").get("detail").toString())
                .contains("LEVEL:1:LIST", "LEVEL:1:READ", "LEVEL:2:COMMENT", "LEVEL:2:REPLY", "LEVEL:2:WRITE", "LEVEL:1:DOWNLOAD");
        assertThat(rules("BOARD_GROUP", id)).hasSize(6);
        assertThat(can(null, "BOARD_GROUP", id, AclPermission.READ)).isTrue();
        assertThat(can(null, "BOARD_GROUP", id, AclPermission.WRITE)).isFalse();
        assertThat(can("board-member", "BOARD_GROUP", id, AclPermission.WRITE)).isTrue();
        assertThat(can("board-member", "BOARD_GROUP", id, AclPermission.MANAGE)).isFalse();

        var duplicate = call("POST", GROUPS, "{\"code\":\"community\",\"name\":\"다른 이름\"}");
        assertProblem(duplicate, 409, GROUPS, "다른 그룹이 쓰는 영문 이름입니다.");
        assertProblem(call("POST", GROUPS, "{\"name\":\"코드 없음\"}"), 400, GROUPS, "영문 이름을 입력하세요.");
        assertThat(call("POST", GROUPS, "{\"code\":\"9bad\",\"name\":\"x\"}").statusCode()).isEqualTo(400);

        var updated = call("PUT", GROUPS + "/" + id, "{\"code\":\"ignored\",\"name\":\"모임\",\"active\":false}");
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(JsonPath.parse(updated.body()).read("$.code", String.class)).isEqualTo("community");
        assertThat(JsonPath.parse(updated.body()).read("$.active", Boolean.class)).isFalse();
        assertThat(lastAudit("BOARD_GROUP_UPDATE")).containsEntry("target_id", String.valueOf(id));
        assertProblemAt(call("PUT", GROUPS + "/999999", "{\"name\":\"x\"}"), 404, GROUPS + "/999999");

        long boardId = createBoard(id, "community_free");
        assertProblem(call("DELETE", GROUPS + "/" + id, ""), 409, GROUPS + "/" + id,
                "게시판이 있는 그룹은 삭제할 수 없습니다. 게시판을 다른 그룹으로 옮기거나 먼저 삭제하세요.");
        assertThat(call("DELETE", BOARDS + "/" + boardId, "").statusCode()).isEqualTo(204);
        assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(rules("BOARD_GROUP", id)).as("the group's rules go with it").isEmpty();
        assertThat(lastAudit("BOARD_GROUP_DELETE")).containsEntry("target_id", String.valueOf(id));
    }

    private List<Long> boardsIn(long groupId) {
        return boardRepository.findByGroup_IdOrderBySortOrderAscIdAsc(groupId).stream().map(Board::getId).toList();
    }

    private List<Long> groupsAmong(long... ids) {
        var wanted = java.util.Arrays.stream(ids).boxed().toList();
        return boardGroupRepository.findAllByOrderBySortOrderAscIdAsc().stream().map(BoardGroup::getId)
                .filter(wanted::contains).toList();
    }

    @Test
    void groupsAndBoardsJoinAtTheEndAndMoveWithTheArrows() throws Exception {
        long first = createGroup("order_first", "순서 하나");
        long second = createGroup("order_second", "순서 둘");
        assertThat(groupsAmong(first, second)).as("a new group goes last").containsExactly(first, second);
        long a = createBoard(first, "order_a");
        long b = createBoard(first, "order_b");
        long c = createBoard(second, "order_c");
        assertThat(boardsIn(first)).as("a new board goes last in its group").containsExactly(a, b);

        var up = "{\"direction\":\"UP\"}";
        assertThat(call("PATCH", GROUPS + "/boards/" + b + "/place", up).statusCode()).isEqualTo(204);
        assertThat(boardsIn(first)).containsExactly(b, a);
        assertThat(lastAudit("BOARD_PLACE")).containsEntry("target_id", String.valueOf(b))
                .containsEntry("path", GROUPS + "/boards/{id}/place");
        assertThat(call("PATCH", GROUPS + "/boards/" + b + "/place", up).statusCode()).as("already first").isEqualTo(204);
        assertThat(boardsIn(first)).containsExactly(b, a);

        var edited = call("PUT", BOARDS + "/" + b, board(first, "order_b", 30, "SHOW_TEXT"));
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(boardsIn(first)).as("editing keeps its place").containsExactly(b, a);
        var moved = call("PUT", BOARDS + "/" + b, board(second, "order_b", 30, "SHOW_TEXT"));
        assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
        assertThat(boardsIn(second)).as("another group takes it at the end").containsExactly(c, b);

        assertThat(call("PATCH", GROUPS + "/" + second + "/place", up).statusCode()).isEqualTo(204);
        assertThat(groupsAmong(first, second)).containsExactly(second, first);
        assertThat(lastAudit("BOARD_GROUP_PLACE")).containsEntry("target_id", String.valueOf(second))
                .containsEntry("path", GROUPS + "/{id}/place");
        var renamed = call("PUT", GROUPS + "/" + second, "{\"name\":\"순서 둘\",\"active\":true}");
        assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
        assertThat(groupsAmong(first, second)).as("editing keeps its place").containsExactly(second, first);

        assertProblemAt(call("PATCH", GROUPS + "/" + first + "/place", "{}"), 400, GROUPS + "/" + first + "/place");
        assertProblemAt(call("PATCH", GROUPS + "/boards/999999/place", up), 404, GROUPS + "/boards/999999/place");
    }

    @Test
    void boardsAreValidatedAndCanMoveToAnotherGroup() throws Exception {
        long notice = createGroup("notice_group", "공지");
        long other = createGroup("other_group", "기타");

        var response = call("POST", BOARDS, board(notice, " Notice ", 15, "HIDE"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        long id = json.read("$.id", Long.class);
        assertThat(json.read("$.code", String.class)).isEqualTo("notice");
        assertThat(json.read("$.groupName", String.class)).isEqualTo("공지");
        assertThat(json.read("$.description", String.class)).as("blank is none").isNull();
        assertThat(json.read("$.pageRows", Integer.class)).isEqualTo(15);
        assertThat(json.read("$.deletedCommentDisplay", String.class)).isEqualTo("HIDE");
        assertThat(json.read("$.ownRules", Boolean.class)).isFalse();
        assertThat(lastAudit("BOARD_CREATE")).containsEntry("target_id", String.valueOf(id));
        assertThat(rules("BOARD", id)).as("a new board follows its group").isEmpty();

        assertProblem(call("POST", BOARDS, board(notice, "notice", 20, "SHOW_TEXT")), 409, BOARDS, "다른 게시판이 쓰는 영문 주소입니다.");
        for (var word : List.of("recent", "recent2", "popular", "popular2", " Links ")) {
            assertProblem(call("POST", BOARDS, board(notice, word, 20, "SHOW_TEXT")), 400, BOARDS,
                    "첫 화면 배치에서 쓰는 말이라 영문 주소로 쓸 수 없습니다(recent, recent2, popular, popular2, links).");
        }
        assertThat(call("POST", BOARDS, board(notice, "rows", 4, "SHOW_TEXT")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BOARDS, board(notice, "rows", 101, "SHOW_TEXT")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BOARDS, board(notice, "Bad-Code", 20, "SHOW_TEXT")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BOARDS, board(notice, "display", 20, "HIDE_ALL")).statusCode()).isEqualTo(400);
        assertProblem(call("POST", BOARDS, board(999999, "orphan", 20, "SHOW_TEXT")), 400, BOARDS, "게시판 그룹을 찾을 수 없습니다.");

        var moved = call("PUT", BOARDS + "/" + id, board(other, "renamed", 30, "SHOW_TEXT"));
        assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
        json = JsonPath.parse(moved.body());
        assertThat(json.read("$.code", String.class)).as("the code never changes").isEqualTo("notice");
        assertThat(json.read("$.groupId", Long.class)).isEqualTo(other);
        assertThat(json.read("$.deletedCommentDisplay", String.class)).isEqualTo("SHOW_TEXT");
        assertThat(lastAudit("BOARD_UPDATE")).containsEntry("target_id", String.valueOf(id));
        assertThat(jdbcTemplate.queryForObject("SELECT board_group_id FROM boards WHERE id = ?", Long.class, id)).isEqualTo(other);
    }

    @Test
    void votingIsSwitchedOnPerBoard() throws Exception {
        long group = createGroup("vote_group", "추천");
        long id = createBoard(group, "vote_board");
        assertThat(jdbcTemplate.queryForMap("SELECT use_recommend, use_disrecommend, show_votes_in_list, use_scrap FROM boards WHERE id = ?", id))
                .as("off by default").containsValues(false, false, false, false);
        assertThat(jdbcTemplate.queryForObject("SELECT secret_mode FROM boards WHERE id = ?", String.class, id)).isEqualTo("OFF");
        assertThat(jdbcTemplate.queryForObject("SELECT secret_comments_shared FROM boards WHERE id = ?", Boolean.class, id))
                .as("secret comments are their authors' only until the board says so").isFalse();

        var saved = call("PUT", BOARDS + "/" + id, """
                {"groupId":%d,"name":"추천 게시판","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT",
                 "active":true,"useRecommend":true,"useDisrecommend":false,"showVotesInList":true,"useReport":true,
                 "useScrap":true,"secretMode":"OPTIONAL","secretCommentsShared":true,"secretPostsShared":true,"editLockComments":2,"deleteLockComments":0,
                 "authorClosesComments":true,"closeCommentsFrom":5}
                """.formatted(group));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        var json = JsonPath.parse(saved.body());
        assertThat(json.read("$.useRecommend", Boolean.class)).isTrue();
        assertThat(json.read("$.useDisrecommend", Boolean.class)).isFalse();
        assertThat(json.read("$.showVotesInList", Boolean.class)).isTrue();
        assertThat(json.read("$.useReport", Boolean.class)).isTrue();
        assertThat(json.read("$.useScrap", Boolean.class)).isTrue();
        assertThat(json.read("$.secretMode", String.class)).isEqualTo("OPTIONAL");
        assertThat(json.read("$.secretCommentsShared", Boolean.class)).isTrue();
        assertThat(json.read("$.secretPostsShared", Boolean.class)).isTrue();
        assertThat(json.read("$.editLockComments", Integer.class)).isEqualTo(2);
        assertThat(json.read("$.deleteLockComments", Integer.class)).isZero();
        assertThat(json.read("$.authorClosesComments", Boolean.class)).isTrue();
        assertThat(json.read("$.closeCommentsFrom", Integer.class)).isEqualTo(5);
        assertThat(lastAudit("BOARD_UPDATE")).containsEntry("target_id", String.valueOf(id));
        assertThat(jdbcTemplate.queryForMap("SELECT use_recommend, use_disrecommend, show_votes_in_list FROM boards WHERE id = ?", id))
                .containsEntry("USE_RECOMMEND", true).containsEntry("USE_DISRECOMMEND", false).containsEntry("SHOW_VOTES_IN_LIST", true);
        assertThat(jdbcTemplate.queryForObject("SELECT use_report FROM boards WHERE id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT use_scrap FROM boards WHERE id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT secret_mode FROM boards WHERE id = ?", String.class, id)).isEqualTo("OPTIONAL");
    }

    @Test
    void theNewMarkHoursAreSetPerBoard() throws Exception {
        long group = createGroup("mark_group", "새 글");
        long id = createBoard(group, "mark_board");
        assertThat(jdbcTemplate.queryForObject("SELECT new_mark_hours FROM boards WHERE id = ?", Integer.class, id))
                .as("24 hours by default").isEqualTo(24);
        var body = """
                {"groupId":%d,"name":"새 글 게시판","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT",
                 "active":true,"newMarkHours":%d}
                """;
        var saved = call("PUT", BOARDS + "/" + id, body.formatted(group, 72));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.newMark.hours", Integer.class)).isEqualTo(72);
        assertThat(call("PUT", BOARDS + "/" + id, body.formatted(group, 0)).statusCode()).as("0 = no mark").isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT new_mark_hours FROM boards WHERE id = ?", Integer.class, id)).isZero();
        for (int wrong : new int[]{-1, 8761}) {
            var refused = call("PUT", BOARDS + "/" + id, body.formatted(group, wrong));
            assertThat(refused.statusCode()).as(String.valueOf(wrong)).isEqualTo(400);
            assertThat(refused.body()).contains("새 글 표시는 0~8760시간이어야 합니다.");
        }
    }

    @Test
    void theSkinsAreChosenFromTheBuiltInOnes() throws Exception {
        long group = createGroup("skin_group", "스킨");
        long id = createBoard(group, "skin_board");
        assertThat(jdbcTemplate.queryForObject("SELECT skin FROM boards WHERE id = ?", String.class, id))
                .as("basic by default").isEqualTo("basic");
        var body = """
                {"groupId":%d,"name":"스킨 게시판","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT",
                 "active":true,"skin":"%s"}
                """;
        var saved = call("PUT", BOARDS + "/" + id, body.formatted(group, "gallery"));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.skin", String.class)).isEqualTo("gallery");
        for (var wrong : new String[]{"nope", "../x"}) {
            var refused = call("PUT", BOARDS + "/" + id, body.formatted(group, wrong));
            assertThat(refused.statusCode()).as(wrong).isEqualTo(400);
            assertThat(refused.body()).contains("스킨을 다시 고르세요.");
        }
        assertThat(jdbcTemplate.queryForObject("SELECT skin FROM boards WHERE id = ?", String.class, id)).isEqualTo("gallery");
        assertThat(get("/admin/boards")).contains("name=\"skin\" value=\"basic\" data-about=\"제목이 한 줄씩 나오는 보통 게시판\" checked=\"checked\"",
                "name=\"skin\" value=\"gallery\"", "data-skin=\"gallery\"");

        var latest = """
                {"groupId":%d,"name":"스킨 게시판","pageRows":20,"deletedCommentDisplay":"SHOW_TEXT",
                 "active":true,"skin":"gallery","latestSkin":"%s"}
                """;
        var latestSaved = call("PUT", BOARDS + "/" + id, latest.formatted(group, "gallery"));
        assertThat(latestSaved.statusCode()).as(latestSaved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(latestSaved.body()).read("$.latestSkin", String.class)).isEqualTo("gallery");
        var refused = call("PUT", BOARDS + "/" + id, latest.formatted(group, "nope"));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("최신글 스킨을 다시 고르세요.");
        assertThat(get("/admin/boards")).contains("name=\"latestSkin\"", "data-latest-skin=\"gallery\"");
    }

    @Test
    void aBoardFollowsItsGroupUntilItHasPermissionsOfItsOwn() throws Exception {
        long group = createGroup("acl_group", "권한 그룹");
        long id = createBoard(group, "vip_only");
        assertThat(can(null, "BOARD", id, AclPermission.READ)).as("from the group's starting rules").isTrue();
        assertThat(can("board-member", "BOARD", id, AclPermission.COMMENT)).isTrue();

        var saved = call("PUT", "/api/admin/acl/BOARD/" + id, """
                {"grants":[{"subjectType":"GROUP","subjectKey":"BOARD_VIP","permission":"READ"},
                           {"subjectType":"GROUP","subjectKey":"BOARD_VIP","permission":"WRITE"}]}
                """);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.permissions", List.class))
                .containsExactly("LIST", "READ", "WRITE", "REPLY", "COMMENT", "DOWNLOAD", "MANAGE");
        assertThat(can(null, "BOARD", id, AclPermission.READ)).isFalse();
        assertThat(can("board-member", "BOARD", id, AclPermission.READ)).isFalse();
        assertThat(can("board-vip", "BOARD", id, AclPermission.WRITE)).isTrue();
        assertThat(can("board-vip", "BOARD", id, AclPermission.COMMENT)).as("unchecked is denied").isFalse();
        assertThat(get("/admin/boards")).contains("따로 정함");

        assertThat(call("PUT", "/api/admin/acl/BOARD/" + id, "{\"grants\":[]}").statusCode()).isEqualTo(200);
        assertThat(can(null, "BOARD", id, AclPermission.READ)).as("back to the group's").isTrue();

        call("PUT", "/api/admin/acl/BOARD/" + id, "{\"grants\":[{\"subjectType\":\"LEVEL\",\"subjectKey\":\"2\",\"permission\":\"READ\"}]}");
        assertThat(call("DELETE", BOARDS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(rules("BOARD", id)).as("the board's rules go with it").isEmpty();
        assertThat(lastAudit("BOARD_DELETE")).containsEntry("target_id", String.valueOf(id));
    }

    @Test
    void theScreensShowGroupsBoardsAndThePermissionDialog() throws Exception {
        long group = createGroup("screen_group", "화면 그룹");
        createBoard(group, "screen_board");

        var groups = get("/admin/board-groups");
        assertThat(groups).contains("<title>게시판 그룹 | Javaboard</title>", "board-groups-ui/board-groups-",
                "common-ui/acl-", "id=\"acl-dialog\"", "screen_group", "화면 그룹", "data-type=\"BOARD_GROUP\"");
        assertThat(groups).containsPattern("<a href=\"/admin/board-groups\"[^>]*class=\"[^\"]*\\bactive\\b");
        assertThat(groups).satisfies(inOrder("href=\"/admin/member-groups\"", "href=\"/admin/board-groups\"",
                "게시판 그룹", "href=\"/admin/boards\"", "게시판 관리", "href=\"/admin/users\""));

        var boards = get("/admin/boards");
        assertThat(boards).contains("<title>게시판 관리 | Javaboard</title>", "boards-ui/boards-", "screen_board",
                "그룹과 같음", "data-parent-type=\"BOARD_GROUP\"", "name=\"deletedCommentDisplay\" value=\"HIDE\"",
                "흔적 없이");
        assertThat(boards).containsPattern("<option value=\"" + group + "\">화면 그룹</option>");
    }

    /** Who looks after a board is chosen by nickname, never by username; one who could not is refused with the reason. */
    @Test
    void aBoardIsGivenToAMemberByNickname() throws Exception {
        long group = createGroup("keep_group", "맡길 그룹");
        long board = createBoard(group, "keep_board");
        members().nickname("board-vip", "맡을사람");
        var path = "/api/admin/acl/BOARD/" + board;

        var found = member(path, ADMIN, "맡을사람");
        assertThat(found.statusCode()).as(found.body()).isEqualTo(200);
        assertThat(found.body()).doesNotContain("board-vip");
        var json = JsonPath.parse(found.body());
        assertThat(json.read("$.label", String.class)).isEqualTo("맡을사람");
        var id = json.read("$.subjectKey", String.class);

        assertProblem(member(path, ADMIN, "board-vip"), 400, path + "/member", "회원을 찾을 수 없습니다.");
        var blocked = userRepository.save(new User("board-blocked", passwordEncoder.encode(PASSWORD)));
        blocked.setStatus(MemberStatus.BLOCKED);
        userRepository.save(blocked);
        members().nickname("board-blocked", "막힌사람");
        assertThat(member(path, ADMIN, "막힌사람").body()).contains("맡길 수 없는 회원입니다");
        assertThat(member(path, "board-no-menu", "맡을사람").statusCode()).as("needs the board menu").isEqualTo(403);

        // The group's keeper is told on the board's table while the board follows it, and after it has rules of its own.
        var manage = "{\"grants\":[{\"subjectType\":\"USER\",\"subjectKey\":\"" + id + "\",\"permission\":\"MANAGE\"}]}";
        assertThat(call("PUT", "/api/admin/acl/BOARD_GROUP/" + group, manage).statusCode()).isEqualTo(200);
        var view = JsonPath.parse(send(request(path, ADMIN, PASSWORD)).body());
        assertThat(view.read("$.inherited", Boolean.class)).isTrue();
        assertThat(view.<List<String>>read("$.parentRows[*].label")).containsExactly("맡을사람");
        assertThat(view.<List<String>>read("$.rows[?(@.subjectType=='USER')].label")).isEmpty();
        assertThat(can("board-vip", "BOARD", board, AclPermission.MANAGE)).isTrue();
        assertThat(JsonPath.parse(send(request("/api/admin/acl/BOARD_GROUP/" + group, ADMIN, PASSWORD)).body())
                .<List<Object>>read("$.parentRows")).as("nothing above a group").isEmpty();
    }

    private HttpResponse<String> member(String path, String administrator, String nickname) throws Exception {
        return send(request(path + "/member?nickname=" + URLEncoder.encode(nickname, StandardCharsets.UTF_8), administrator, PASSWORD));
    }

    @Test
    void theListOpensBoardsAndOffersDeletingOnlyThoseWithoutPosts() throws Exception {
        long group = createGroup("row_group", "줄 그룹");
        long empty = createBoard(group, "row_empty");
        long written = createBoard(group, "row_written");
        long closed = createBoard(group, "row_closed");
        articleRepository.save(Article.post(boardRepository.findById(written).orElseThrow(),
                userRepository.findByUsername("board-member").orElseThrow(), "남은 글", "본문", false));
        assertThat(call("PUT", BOARDS + "/" + closed, board(group, "row_closed", 20, "SHOW_TEXT")
                .replace("\"description\"", "\"active\":false,\"description\"")).statusCode()).isEqualTo(200);

        var page = get("/admin/boards");
        assertThat(row(page, empty)).contains("href=\"/boards/row_empty\"", ">열림<").doesNotContain("disabled=\"disabled\"");
        assertThat(row(page, written)).contains("disabled=\"disabled\"", "글이 있어 삭제할 수 없습니다.");
        assertThat(row(page, closed)).contains(">닫힘<").doesNotContain("href=\"/boards/row_closed\"", "그룹이 닫힘");

        assertThat(call("PUT", GROUPS + "/" + group, "{\"name\":\"줄 그룹\",\"active\":false}").statusCode()).isEqualTo(200);
        assertThat(row(get("/admin/boards"), empty)).as("closed with its group").contains(">닫힘<", "그룹이 닫힘")
                .doesNotContain("href=\"/boards/row_empty\"");
    }

    private static String row(String page, long board) {
        var start = page.indexOf("class=\"board-row\" data-id=\"" + board + "\"");
        assertThat(start).as("row of " + board).isPositive();
        return page.substring(start, page.indexOf("</tr>", start));
    }

    private String get(String path) throws Exception {
        try (var client = browser()) {
            login(client, ADMIN, PASSWORD);
            var response = get(client, path);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            return response.body();
        }
    }

    /** The permission table's address is every resource's, so the service asks for the menu of the one it is about. */
    @Test
    void theAclTableNeedsTheMenuOfItsResource() throws Exception {
        long board = createBoard(createGroup("menu_group", "메뉴 그룹"), "menu_board");
        var path = "/api/admin/acl/BOARD/" + board;
        assertThat(send(request(path, "board-no-menu", PASSWORD)).statusCode()).isEqualTo(403);
        assertThat(sendJson("PUT", path, "board-no-menu", PASSWORD, "{\"grants\":[]}").statusCode()).isEqualTo(403);
    }
}
