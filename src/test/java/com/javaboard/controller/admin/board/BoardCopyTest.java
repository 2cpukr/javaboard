package com.javaboard.controller.admin.board;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A board saved with what it takes from another one (다른 게시판 설정 복사: 권한·포인트·양식·안내문·스킨 설정): it gets all of
 * them or is not saved, so a new board is never open with its group's permissions instead of the copied ones.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardCopyTest extends BoardWebTest {

    private static final String ADMIN = "bcp-admin";
    private static final String BOARDS = "/api/admin/boards";
    private static final String PLAIN = BoardSettings.DEFAULT_SKIN;
    private static final String ALL = "\"acl\":true,\"points\":true,\"writeTexts\":true,\"skinOptions\":true";

    private Long group;
    private Board source;

    @BeforeAll
    void seed() throws Exception {
        menuAdmin(ADMIN, PASSWORD);
        var boardGroup = openGroup("bcp_group", "복사 그룹");
        group = boardGroup.getId();
        source = board(boardGroup, "bcp_source", "복사 원본", true);
        save("/api/admin/acl/BOARD/" + source.getId(), "{\"grants\":[" + level("READ", 3) + "," + level("LIST", 2) + "]}");
        save(BOARDS + "/" + source.getId() + "/points", "{\"enabled\":true,\"write\":7,\"read\":-5,\"comment\":0,"
                + "\"articleDelete\":0,\"commentDelete\":0,\"recommended\":0}");
        save(BOARDS + "/" + source.getId() + "/write-texts", "{\"template\":\"■ 상품명:\",\"templateEnabled\":true,"
                + "\"noticeDoc\":\"{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"paragraph\\\",\\\"content\\\":[{\\\"type\\\":\\\"text\\\",\\\"text\\\":\\\"거래 전 확인하세요.\\\",\\\"marks\\\":[{\\\"type\\\":\\\"bold\\\"}]}]}]}\",\"noticePosition\":\"TOP\"}");
        save(BOARDS + "/" + source.getId(), board("bcp_source", "qna", null));
        save(BOARDS + "/" + source.getId() + "/skin-options",
                "{\"values\":{\"feePercent\":20,\"minReward\":100,\"maxReward\":5000,\"paidDays\":45}}");
    }

    private static String level(String permission, int level) {
        return "{\"subjectType\":\"LEVEL\",\"subjectKey\":\"" + level + "\",\"permission\":\"" + permission + "\"}";
    }

    private String board(String code, String skin, String copy) {
        return "{\"groupId\":" + group + ",\"code\":\"" + code + "\",\"name\":\"게시판 " + code + "\",\"pageRows\":20,"
                + "\"deletedCommentDisplay\":\"SHOW_TEXT\",\"skin\":\"" + skin + "\"" + (copy == null ? "" : ",\"copy\":{" + copy + "}") + "}";
    }

    private void save(String path, String body) throws Exception {
        var saved = sendJson("PUT", path, ADMIN, PASSWORD, body);
        assertThat(saved.statusCode()).as(path + " " + saved.body()).isEqualTo(200);
    }

    private HttpResponse<String> create(String code, String skin, String copy) throws Exception {
        return sendJson("POST", BOARDS, ADMIN, PASSWORD, board(code, skin, copy));
    }

    private Long created(String code, String skin, String copy) throws Exception {
        var response = create(code, skin, copy);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private String from(Board board) {
        return "\"from\":" + board.getId();
    }

    private String read(Long id, String part) throws Exception {
        return send(request(BOARDS + "/" + id + "/" + part, ADMIN, PASSWORD)).body();
    }

    private List<String> grants(Long id) {
        return aclPolicyRepository.findByResourceTypeAndResourceKey("BOARD", String.valueOf(id)).stream()
                .map(rule -> rule.getSubjectType() + ":" + rule.getSubjectKey() + ":" + rule.getAction()).sorted().toList();
    }

    @Test
    void aNewBoardTakesEveryChosenPartInTheSaveThatMakesIt() throws Exception {
        var response = create("bcp_all", "qna", from(source) + "," + ALL);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var id = JsonPath.parse(response.body()).read("$.id", Long.class);
        assertThat(grants(id)).containsExactly("LEVEL:2:LIST", "LEVEL:3:READ").isEqualTo(grants(source.getId()));
        for (var part : List.of("points", "write-texts", "skin-options")) {
            assertThat(read(id, part)).as(part).isEqualTo(read(source.getId(), part));
        }
        assertThat(read(id, "points")).contains("\"write\":7", "\"read\":-5");
        assertThat(read(id, "write-texts")).contains("■ 상품명:", "거래 전 확인하세요.", "bold");
        assertThat(read(id, "skin-options")).contains("\"value\":45");
        for (var action : List.of("BOARD_CREATE", "BOARD_POINT_UPDATE", "BOARD_WRITE_TEXTS_UPDATE", "BOARD_SKIN_OPTIONS_UPDATE")) {
            assertThat(lastAudit(action)).as(action).containsEntry("target_id", String.valueOf(id));
        }
    }

    @Test
    void onlyTheChosenPartsAreTaken() throws Exception {
        var id = created("bcp_points", PLAIN, from(source) + ",\"points\":true,\"skinOptions\":true");
        assertThat(read(id, "points")).contains("\"write\":7");
        assertThat(grants(id)).as("it follows its group").isEmpty();
        assertThat(read(id, "write-texts")).doesNotContain("■ 상품명:");
        assertThat(jdbcTemplate.queryForObject("SELECT skin_options FROM boards WHERE id = ?", String.class, id))
                .as("another skin's settings mean nothing here").isNull();
    }

    @Test
    void whenAPartIsRefusedTheBoardIsNotMadeAtAll() throws Exception {
        // Its table is empty (the rule is not one the table shows), though it does not follow its group.
        var hidden = board(groupRepository.findById(group).orElseThrow(), "bcp_hidden", "숨은 규칙", true);
        aclPolicyRepository.save(new AclPolicy("BOARD", String.valueOf(hidden.getId()), AclPermission.READ, AclSubjectType.LEVEL, "1",
                AclEffect.DENY, 10));
        var refused = create("bcp_refused", PLAIN, from(hidden) + ",\"points\":true,\"acl\":true");
        assertProblem(refused, 400, BOARDS, "가져올 수 있는 권한이 없습니다. 권한은 빼고 가져온 뒤 따로 정해 주세요.");
        assertThat(boardRepository.findByCode("bcp_refused")).as("not left open to its group's readers").isEmpty();

        assertProblem(create("bcp_refused", PLAIN, "\"from\":987654321,\"points\":true"), 400, BOARDS,
                "설정을 가져올 게시판을 찾을 수 없습니다.");
        assertThat(create("bcp_refused", PLAIN, "\"points\":true").body()).contains("가져올 게시판을 고르세요.");
        assertThat(boardRepository.findByCode("bcp_refused")).isEmpty();
    }

    @Test
    void aBoardChangedToFollowItsGroupLikeTheOtherLosesItsOwnPermissions() throws Exception {
        var id = created("bcp_changed", "qna", from(source) + ",\"acl\":true");
        assertThat(grants(id)).isNotEmpty();
        var following = created("bcp_following", PLAIN, null);
        save(BOARDS + "/" + id, board("bcp_changed", "qna", "\"from\":" + following + ",\"acl\":true"));
        assertThat(grants(id)).isEmpty();
    }

    /** Someone who looked after the board and is gone since does not keep it from being copied. */
    @Test
    void aMemberWhoIsGoneIsLeftOut() throws Exception {
        var keeper = members().member("bcp-gone", PASSWORD, "떠난지킴이");
        var kept = created("bcp_kept", PLAIN, null);
        save("/api/admin/acl/BOARD/" + kept, "{\"grants\":[" + level("READ", 2)
                + ",{\"subjectType\":\"USER\",\"subjectKey\":\"" + keeper.getId() + "\",\"permission\":\"MANAGE\"}]}");
        jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", keeper.getId());
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", keeper.getId());
        var id = created("bcp_left_out", PLAIN, "\"from\":" + kept + ",\"acl\":true");
        assertThat(grants(id)).containsExactly("LEVEL:2:READ");
    }
}
