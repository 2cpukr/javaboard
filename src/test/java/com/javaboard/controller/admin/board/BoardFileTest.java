package com.javaboard.controller.admin.board;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The boards in the settings file: a board here takes the settings of the file's board chosen for it, nothing of who it is. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardFileTest extends BoardWebTest {

    private static final String SUPER = "bfl-super";
    private static final String BOARDS = "/api/admin/boards";
    private static final String FILE = "/api/admin/settings-file";

    private Long group;
    private Board source;
    private Board target;

    @BeforeAll
    void seed() throws Exception {
        members().admin(SUPER, PASSWORD, AdminRole.SUPER_ADMIN);
        var boardGroup = openGroup("bfl_group", "파일 그룹");
        group = boardGroup.getId();
        source = board(boardGroup, "bfl_source", "파일 원본", true);
        target = board(boardGroup, "bfl_target", "파일 대상", true);
        save(source, "", settings("bfl_source", "파일 원본", "\"skin\":\"qna\",\"pageRows\":35,\"useRecommend\":true,\"secretMode\":\"OPTIONAL\","
                + "\"categoryMode\":\"OPTIONAL\",\"categories\":[{\"name\":\"질문\"},{\"name\":\"잡담\"}]"));
        save(source, "/points", "{\"enabled\":true,\"write\":7,\"read\":0,\"comment\":0,\"articleDelete\":0,\"commentDelete\":0,\"recommended\":0}");
        save(source, "/write-texts", "{\"templateDoc\":\"{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"paragraph\\\",\\\"content\\\":[{\\\"type\\\":\\\"text\\\",\\\"text\\\":\\\"■ 증상:\\\",\\\"marks\\\":[{\\\"type\\\":\\\"bold\\\"}]}]}]}\",\"templateEnabled\":true,\"notice\":null,\"noticePosition\":\"NONE\"}");
        save(source, "/skin-options", "{\"values\":{\"feePercent\":20,\"minReward\":100,\"maxReward\":5000,\"paidDays\":45}}");
        save(target, "", settings("bfl_target", "파일 대상", "\"pageRows\":20,\"categoryMode\":\"OPTIONAL\",\"categories\":[{\"name\":\"잡담\"}]"));
    }

    private String settings(String code, String name, String rest) {
        return "{\"groupId\":" + group + ",\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"deletedCommentDisplay\":\"SHOW_TEXT\"," + rest + "}";
    }

    private void save(Board board, String part, String body) throws Exception {
        var saved = sendJson("PUT", BOARDS + "/" + board.getId() + part, SUPER, PASSWORD, body);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    }

    private String read(Board board, String part) throws Exception {
        return send(request(BOARDS + "/" + board.getId() + "/" + part, SUPER, PASSWORD)).body();
    }

    private String file() throws Exception {
        return send(request(FILE + "?part=boards", SUPER, PASSWORD)).body();
    }

    private DocumentContext compare(String file, String boards) throws Exception {
        var response = sendJson("POST", FILE + "/compare", SUPER, PASSWORD, "{\"file\":" + file + ",\"boards\":{" + boards + "}}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.parse(response.body());
    }

    private static int placeOf(String file) {
        List<String> names = JsonPath.read(file, "$.parts.boards.boards[*].name");
        return names.indexOf("파일 원본");
    }

    private List<Map<String, String>> lines(DocumentContext compared, Board board) {
        return compared.read("$.parts[0].boards.here[?(@.id == " + board.getId() + ")].lines[*]");
    }

    @Test
    void aChosenBoardTakesTheSettingsAndKeepsWhatItIs() throws Exception {
        var file = file();
        assertThat(file).as("nothing that names a person or a permission").doesNotContain("grants", "groupId", "manager", SUPER);
        assertThat(lines(compare(file, ""), target)).as("nothing is chosen by itself").isEmpty();
        assertThat(lines(compare(file, "\"" + source.getId() + "\":" + placeOf(file)), source)).as("the same settings").isEmpty();

        var chosen = "\"" + target.getId() + "\":" + placeOf(file);
        var compared = compare(file, chosen);
        assertThat(lines(compared, target)).extracting(line -> line.get("name") + " " + line.get("now") + " " + line.get("value"))
                .contains("스킨 기본 Q&A", "한 쪽에 보이는 글 20 35", "추천 아니요 예", "비밀글 안 씀 작성자 선택", "카테고리 더하기 null 질문",
                        "글쓰기 포인트 0 7", "글쓰기 양식  ■ 증상:", "글쓰기 양식 입력 방식 텍스트 웹편집기");
        assertThat(boardRepository.findById(target.getId()).orElseThrow().getPageRows()).as("nothing is changed yet").isEqualTo(20);

        var body = "{\"file\":" + file + ",\"boards\":{" + chosen + "},\"seen\":\"%s\"}";
        assertThat(sendJson("PUT", FILE, SUPER, PASSWORD, body.formatted("other")).statusCode()).isEqualTo(409);
        var applied = sendJson("PUT", FILE, SUPER, PASSWORD, body.formatted(compared.read("$.seen", String.class)));
        assertThat(applied.statusCode()).as(applied.body()).isEqualTo(204);

        var board = boardRepository.findById(target.getId()).orElseThrow();
        assertThat(board).extracting(Board::getName, Board::getCode, Board::getSkin, Board::getPageRows)
                .containsExactly("파일 대상", "bfl_target", "qna", 35);
        assertThat(read(target, "points")).isEqualTo(read(source, "points"));
        assertThat(read(target, "write-texts")).isEqualTo(read(source, "write-texts"));
        assertThat(read(target, "skin-options")).isEqualTo(read(source, "skin-options"));
        assertThat(jdbcTemplate.queryForList("SELECT name FROM board_categories WHERE board_id = ? ORDER BY sort_order", String.class, target.getId()))
                .containsExactly("잡담", "질문");
        assertThat(lines(compare(file, chosen), target)).as("so already").isEmpty();
    }

    @Test
    void aBoardThatCannotTakeTheSettingsIsNamedAndLeftOut() throws Exception {
        var file = file().replace("\"pageRows\":35", "\"pageRows\":3500");
        var compared = compare(file, "\"" + target.getId() + "\":" + placeOf(file));
        assertThat(lines(compared, target)).isEmpty();
        assertThat(compared.read("$.refused[0].key", String.class)).isEqualTo("파일 대상");
        assertThat(compared.read("$.refused[0].reason", String.class)).contains("5~100");
        assertThat(sendJson("POST", FILE + "/compare", SUPER, PASSWORD, "{\"file\":" + file + ",\"boards\":{\"" + target.getId() + "\":999}}").statusCode())
                .isEqualTo(400);
    }
}
