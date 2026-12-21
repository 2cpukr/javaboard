package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The pictures shown in posts ask the database only once for what was just checked ({@code ShownPictures}): a picture
 * a visitor opened costs the next visitor nothing, a member who opened a post gets its other pictures without the
 * post and the permissions being read again, and nobody is let in by what another reader opened. Usernames start with
 * "picq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.attachment.picture-cache=60s"})
class PictureQueriesTest extends BoardWebTest {

    private Board open;
    private Board membersOnly;

    @BeforeAll
    void seed() {
        members(Map.of("picq-writer", "사진쓴이", "picq-reader", "사진읽은이"));
        var group = openGroup("picq_group", "사진 그룹");
        open = board(group, "picq_open");
        membersOnly = board(group, "picq_members");
        // Its own rules, so the group's (visitors read) do not apply.
        allow("BOARD", membersOnly.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
        allow("BOARD", membersOnly.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", membersOnly.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
    }

    private Board board(BoardGroup group, String code) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 3, 100, "", true, ImagePosition.TOP, 800, false))));
    }

    /** A post with two pictures; the addresses of both. */
    private List<String> pictures(Board board, String title) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        long article = postId(submitMultipart(member("picq-writer"), path, path, fields(title, "사진 내용", false),
                List.of(new Part("files", "하나.png", "image/png", png(40, 30)),
                        new Part("files", "둘.png", "image/png", png(50, 30)))));
        return jdbcTemplate.queryForList("SELECT id FROM article_attachments WHERE article_id = ? ORDER BY position",
                Long.class, article).stream()
                .map(id -> "/boards/" + board.getCode() + "/" + article + "/files/" + id + "/image").toList();
    }

    private int status(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray()).statusCode();
    }

    private static long reads(List<String> statements, String table) {
        return statements.stream().filter(sql -> sql.contains(" from " + table + " ")).count();
    }

    @Test
    void aPictureAVisitorOpenedCostsTheNextVisitorNoQuery() throws Exception {
        var picture = pictures(open, "방문자 사진").get(0);
        assertThat(status(browser(), picture)).isEqualTo(200);
        var another = browser();
        var statements = SqlLog.during(() -> assertThat(status(another, picture)).isEqualTo(200));
        assertThat(reads(statements, "article_attachments")).isZero();
        assertThat(reads(statements, "articles")).isZero();
    }

    @Test
    void aMemberWhoOpenedAPostGetsItsOtherPicturesWithoutThePostAndThePermissions() throws Exception {
        var pictures = pictures(open, "회원 사진");
        var reader = member("picq-reader");
        assertThat(status(reader, pictures.get(0))).isEqualTo(200);
        var statements = SqlLog.during(() -> assertThat(status(reader, pictures.get(1))).isEqualTo(200));
        assertThat(reads(statements, "article_attachments")).isEqualTo(1);
        assertThat(reads(statements, "articles")).isZero();
        assertThat(reads(statements, "user_group_members")).isZero();
    }

    @Test
    void whatAMemberOpenedDoesNotLetAVisitorIn() throws Exception {
        var picture = pictures(membersOnly, "회원만 보는 사진").get(0);
        assertThat(status(member("picq-reader"), picture)).isEqualTo(200);
        assertThat(status(browser(), picture)).isNotEqualTo(200);
        // ...and the member still gets it.
        assertThat(status(member("picq-reader"), picture)).isEqualTo(200);
    }
}
