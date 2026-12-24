package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.message.MessageBlockService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.util.HtmlUtils;

import java.net.http.HttpClient;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The reply form's 원글 내용 가져오기 button ({@code ReplyQuotes}): it carries the post answered (its words only, without
 * what that quoted itself, a long one cut), also on a form sent back with errors; not for a secret post, a blocked
 * member's post, or a board the member may answer on but not read. Paid posts are in PointTest. Usernames start with
 * "rq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReplyQuoteTest extends BoardWebTest {

    private static final Pattern QUOTE = Pattern.compile("id=\"article-quote\"[^>]*data-quote=\"([^\"]*)\"");
    private static final String HEAD = "\n\n----- 원글 -----\n";

    @Autowired
    private MessageBlockService blocks;

    private Board board;
    private HttpClient writer;
    private HttpClient reader;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("rq-writer", "원글$쓴이", "rq-reader", "답글쓴이", "rq-blocker", "막은이"));
        board = board(openGroup("rq_group", "답글 그룹"), "rq_board", "답글 게시판", true);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", board.getId());
        writer = member("rq-writer");
        reader = member("rq-reader");
    }

    private static String path(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id + "/reply";
    }

    /** The text the button puts in, or {@code null} without the button. */
    private static String quote(String page) {
        var found = QUOTE.matcher(page);
        return found.find() ? HtmlUtils.htmlUnescape(found.group(1)).replace("\r\n", "\n") : null;
    }

    @Test
    void theFormCarriesThePostAnsweredAndTheTextBoxStartsEmpty() throws Exception {
        long post = write(writer, board, "램 네 장", "두 장은 됩니다.\r\n<b>\"네 장\"</b>은 안 됩니다.");
        var form = page(reader, path(board, post));
        assertThat(quote(form)).isEqualTo(HEAD + "두 장은 됩니다.\n<b>\"네 장\"</b>은 안 됩니다.");
        assertThat(form).contains("원글 내용 가져오기", "/site-ui/quote-button").doesNotContain("<b>\"네 장\"")
                .containsPattern("<textarea id=\"article-body\"[^>]*></textarea>");

        var refused = submitForm(reader, path(board, post), path(board, post), fields("", "답글", false));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(quote(refused.body())).as("still there after an error").isEqualTo(quote(form));

        assertThat(page(reader, "/boards/rq_board/write")).doesNotContain("article-quote", "/site-ui/quote-button");
        assertThat(page(writer, "/boards/rq_board/" + post + "/edit")).doesNotContain("article-quote");
    }

    @Test
    void onlyThePostAnsweredIsQuotedNotWhatItQuoted() throws Exception {
        long post = write(writer, board, "첫 글", "첫 글 본문");
        var first = quote(page(reader, path(board, post)));
        long reply = postId(submitForm(reader, path(board, post), path(board, post), fields("답글", "답글 본문" + first, false)));
        assertThat(quote(page(writer, path(board, reply)))).isEqualTo(HEAD + "답글 본문");

        long quoteOnly = postId(submitForm(reader, path(board, post), path(board, post), fields("답글", first, false)));
        assertThat(quote(page(writer, path(board, quoteOnly)))).as("nothing else to show").contains("첫 글 본문");
    }

    @Test
    void aReplyWrittenInTheWebEditorIsQuotedWithoutItsBlockQuotes() throws Exception {
        long post = write(writer, board, "편집기 원글", "편집기 원글 본문");
        long reply = postId(submitForm(reader, path(board, post), path(board, post), fields("답글", "가져온 글\n편집기 답글", false)));
        var doc = """
                {"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"편집기 답글"}]},
                {"type":"blockquote","content":[{"type":"paragraph","content":[{"type":"text","text":"가져온 글"}]}]}]}""";
        jdbcTemplate.update("UPDATE articles SET content_format = 'RICH', content_doc = ? WHERE id = ?", doc, reply);
        assertThat(quote(page(writer, path(board, reply)))).isEqualTo(HEAD + "편집기 답글");

        jdbcTemplate.update("UPDATE articles SET content_format = 'RICH', content_doc = ? WHERE id = ?", doc, post);
        assertThat(quote(page(reader, path(board, post)))).as("a first post's own block quotes stay").isEqualTo(HEAD + "편집기 원글 본문");
    }

    @Test
    void aLongPostIsCutToLeaveRoomForTheReply() throws Exception {
        long post = write(writer, board, "긴 글", "가".repeat(19_990));
        assertThat(quote(page(reader, path(board, post)))).hasSize(16_000).endsWith("가\n…(뒷부분 줄임)");
    }

    @Test
    void aSecretPostIsNotQuoted() throws Exception {
        var fields = fields("비밀", "비밀 본문", false);
        fields.put("secret", "true");
        long post = postId(submitForm(writer, "/boards/rq_board/write", "/boards/rq_board/write", fields));
        assertThat(page(writer, path(board, post))).contains("value=\"Re: 비밀\"").doesNotContain("article-quote", "비밀 본문");
    }

    @Test
    void aBlockedMembersPostIsNotQuoted() throws Exception {
        long post = write(writer, board, "막힌 글", "막힌 본문");
        blocks.block(Long.parseLong(userId("rq-blocker")), "원글$쓴이");
        assertThat(page(member("rq-blocker"), path(board, post))).doesNotContain("article-quote", "막힌 본문");
    }

    @Test
    void aPostTheMemberMayNotReadIsNotQuoted() throws Exception {
        var unread = board(groupRepository.save(new com.javaboard.domain.board.BoardGroup("rq_closed", "못 읽는 그룹", 0, true)),
                "rq_closed", "못 읽는 게시판", true);
        allow("BOARD", unread.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        allow("BOARD", unread.getId(), AclPermission.REPLY, AclSubjectType.LEVEL, "2");
        long post = write(writer, unread, "못 읽는 글", "못 읽는 본문");
        var form = get(reader, path(unread, post));
        assertThat(form.body()).doesNotContain("article-quote", "못 읽는 본문");
    }
}
