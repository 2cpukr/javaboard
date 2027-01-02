package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.collection.CollectionSwitch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내 글 모음: a member puts their own posts in from the post's page and is told who can read each, orders and takes them
 * out, opens and closes the page, and dresses it (style, theme, logo and banner, footer). Usernames start with "pcol-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostCollectionTest extends CollectionWebTest {

    private static final String ADD = MINE + "/add";

    private Board everyone;
    private Board membersOnly;
    private Board fifth;
    private Board off;

    @BeforeAll
    void seed() {
        members(Map.of("pcol-writer", "모음글쓴이", "pcol-dresser", "모음꾸민이", "pcol-empty", "모음빈이", "pcol-other", "모음다른이",
                "pcol-footer", "모음꼬리말이", "pcol-photos", "모음사진이", "pcol-asker", "모음질문이", "pcol-finder", "모음찾는이",
                "pcol-chooser", "모음채택이"));
        var group = openGroup("pcol_group", "모음 그룹");
        everyone = collected(group, "pcol_all", "모음 구축기");
        membersOnly = collectedFrom("2", "pcol_members", "모음 회원 갤러리");
        fifth = collectedFrom("5", "pcol_fifth", "모음 우수회원");
        jdbcTemplate.update("UPDATE users SET member_level = 5 WHERE username = 'pcol-writer'");
        off = board(group, "pcol_off", "모음 안 되는 게시판", true);
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    @Test
    void aPostIsPutInFromItsPageWhichTellsWhoCanReadIt() throws Exception {
        var writer = member("pcol-writer");
        long open = write(writer, everyone, "모두 보는 글", "모두 보는 본문입니다");
        long closed = write(writer, membersOnly, "회원만 보는 글", "회원만 보는 본문입니다");
        long high = write(writer, fifth, "우수회원 글", "우수회원 본문입니다");
        long not = write(writer, off, "못 넣는 글", "본문");

        assertThat(page(writer, post(everyone, open))).contains("모음넣기").doesNotContain("모음빼기");
        assertThat(page(writer, post(off, not))).doesNotContain("모음넣기");
        assertThat(page(member("pcol-other"), post(everyone, open))).as("only the author").doesNotContain("모음넣기");

        assertThat(put(writer, everyone, open)).contains("모음에 넣었습니다. 이 글은 <b>모두 공개</b>",
                "라서 로그인하지 않은 사람도 봅니다.", "지금은 모음이 닫혀 있어", "모음빼기");
        open(writer, true);
        assertThat(put(writer, membersOnly, closed)).contains("이 글은 <b>회원만</b>", "로그인하지 않은 사람에게는 제목만 보입니다.")
                .doesNotContain("지금은 모음이 닫혀 있어");
        assertThat(page(writer, post(fifth, high))).as("not for every member").doesNotContain("모음넣기");
        assertThat(put(writer, fifth, high)).contains("모든 회원이 읽을 수 있는 게시판의 글만 모음에 넣을 수 있습니다.");
        assertThat(page(writer, ADD)).contains("회원만 보는 글").doesNotContain("우수회원 글");
        assertThat(put(writer, off, not)).contains("이 게시판의 글은 모음에 넣을 수 없습니다.");
        put(writer, everyone, open);

        assertThat(page(writer, MINE)).contains("넣은 글 <span>2</span>", ">열려 있음<", address("pcol-writer"))
                .doesNotContain("모두 공개").satisfies(inOrder("회원만 보는 글", "모두 보는 글"));
        assertThat(lastAudit("MEMBER_COLLECTION_UPDATE")).isNotEmpty();

        submitForm(writer, MINE, MINE + "/posts/" + open + "/move", Map.of("to", "UP"));
        assertThat(page(writer, address("pcol-writer"))).as("the member sees the scopes")
                .contains("내 모음을 보고 있습니다", "글 2개", "회원만</span>")
                .satisfies(inOrder("모두 보는 글", "회원만 보는 글"));
        assertThat(page(browser(), address("pcol-writer"))).contains("모음글쓴이의 글 모음", "글 2개", "모두 보는 글",
                        "모두 보는 본문입니다", "회원만 보는 글", "href=\"/login?next=" + address("pcol-writer") + "/" + closed + "\" rel=\"nofollow\"",
                        "회원이 고른 글입니다.")
                .doesNotContain("회원만 보는 본문입니다", "더 있습니다", "모두 공개", "내 모음을 보고 있습니다");

        submitForm(writer, MINE, MINE + "/posts/" + open + "/delete", Map.of());
        assertThat(page(writer, MINE)).contains("넣은 글 <span>1</span>").doesNotContain("모두 보는 글");
        assertThat(page(writer, post(everyone, open))).as("the post itself stays").contains("모두 보는 본문입니다", "모음넣기");
        var removed = submitForm(writer, post(membersOnly, closed), MINE + "/posts/remove",
                Map.of("board", membersOnly.getCode(), "id", String.valueOf(closed)));
        assertThat(page(writer, location(removed).replaceFirst("#.*", ""))).contains("모음에서 뺐습니다. 글은 그대로 있습니다.", "모음넣기");
    }

    /** 글 넣기: the member's own posts on boards that allow it, looked for by title and put in where they stand. */
    @Test
    void ownPostsArePutInFromTheirListAndPutInOrder() throws Exception {
        var finder = member("pcol-finder");
        long first = write(finder, everyone, "찾기 첫 글", "본문");
        long second = write(finder, membersOnly, "찾기 둘째 글", "본문");
        long third = write(finder, everyone, "다른 셋째 글", "본문");
        write(finder, off, "찾기 허용 안 된 글", "본문");
        write(member("pcol-other"), everyone, "찾기 남의 글", "본문");
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", write(finder, everyone, "찾기 비밀 글", "본문"));

        assertThat(page(finder, ADD)).satisfies(inOrder("다른 셋째 글", "찾기 둘째 글", "회원만", "찾기 첫 글"))
                .doesNotContain("찾기 허용 안 된 글", "찾기 남의 글", "찾기 비밀 글", ">넣음<", "모두 공개");
        assertThat(page(finder, ADD + "?q=" + encoded("찾기 글"))).contains("찾기 첫 글", "찾기 둘째 글").doesNotContain("다른 셋째 글");

        var sent = submitForm(finder, ADD, ADD, Map.of("board", membersOnly.getCode(), "id", String.valueOf(second), "q", "찾기"));
        assertThat(location(sent)).isEqualTo(ADD + "?field=TITLE&q=찾기#post-" + second);
        assertThat(page(finder, ADD + "?field=TITLE&q=" + encoded("찾기"))).contains("모음에 넣었습니다. 회원만 봅니다.", ">넣음<", "넣은 글 <span>1</span>");
        for (long id : new long[]{first, third}) {
            submitForm(finder, ADD, ADD, Map.of("board", everyone.getCode(), "id", String.valueOf(id)));
        }
        assertThat(page(finder, MINE)).satisfies(inOrder("다른 셋째 글", "찾기 첫 글", "찾기 둘째 글"));

        move(finder, second, Map.of("to", "TOP"));
        assertThat(page(finder, MINE)).satisfies(inOrder("찾기 둘째 글", "다른 셋째 글", "찾기 첫 글"));
        move(finder, second, Map.of("to", "BEFORE", "before", String.valueOf(first)));
        assertThat(page(finder, MINE)).satisfies(inOrder("다른 셋째 글", "찾기 둘째 글", "찾기 첫 글"));
        assertThat(submitInPlace(finder, MINE, MINE + "/posts/" + third + "/move", Map.of("to", "BEFORE")).statusCode()).isEqualTo(204);
        assertThat(page(finder, MINE)).as("the end").satisfies(inOrder("찾기 둘째 글", "찾기 첫 글", "다른 셋째 글"));
        move(finder, second, Map.of("to", "BEFORE", "before", "999999"));
        assertThat(page(finder, MINE)).as("nothing to go in front of").satisfies(inOrder("찾기 둘째 글", "찾기 첫 글", "다른 셋째 글"));
    }

    private void move(HttpClient client, long post, Map<String, String> to) throws Exception {
        assertThat(location(submitForm(client, MINE, MINE + "/posts/" + post + "/move", to))).isEqualTo(MINE + "#post-" + post);
    }

    private static String encoded(String words) {
        return URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    /** As on its board: for those who may download there. */
    @Test
    void aPictureOfAPostOpensItsOriginalHereToo() throws Exception {
        var group = groupRepository.save(new BoardGroup("pcol_photo_g", "모음 사진 그룹", 0, true));
        grantDefaults("BOARD_GROUP", group.getId());
        allow("BOARD_GROUP", group.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
        var photos = boardRepository.save(new Board(group, "pcol_photos", new BoardSettings("모음 사진", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(false, 1, 100, "", false, ImagePosition.TOP, 200, true),
                new BoardEditor(ContentFormat.RICH))));
        allowCollection(photos, true);
        var photographer = member("pcol-photos");
        long image = editorImage(photographer, photos, png(300, 200));
        var path = "/boards/pcol_photos/write";
        long shown = postId(submitForm(photographer, path, path, pictureFields("모음 사진 글", image)));
        put(photographer, photos, shown);
        open(photographer, true);

        var there = address("pcol-photos") + "/" + shown;
        assertThat(page(member("pcol-other"), there)).contains("href=\"/boards/pcol_photos/images/" + image + "/original\"");
        assertThat(page(browser(), there)).contains("/boards/pcol_photos/images/" + image + "\"").doesNotContain("/original");
    }

    @Test
    void theMenuIsThereWithNoBoardAllowedAndSaysSo() throws Exception {
        var empty = member("pcol-empty");
        var boards = List.of(everyone, membersOnly, fifth);
        try {
            jdbcTemplate.update("UPDATE boards SET use_collection = false");
            assertThat(page(empty, "/my/profile")).contains("id=\"my-collection-link\"");
            assertThat(page(empty, MINE)).contains("아직 모음에 넣을 수 있는 게시판이 없습니다", ">닫혀 있음<");
        } finally {
            boards.forEach(board -> allowCollection(board, true));
        }
        assertThat(page(empty, MINE)).contains("아직 넣은 글이 없습니다");
        siteSettings().put(CollectionSwitch.KEY, "false");
        try {
            assertThat(page(empty, "/my/profile")).doesNotContain("my-collection-link");
            assertThat(get(empty, MINE).statusCode()).isEqualTo(404);
        } finally {
            siteSettings().put(CollectionSwitch.KEY, "true");
        }
    }

    @Test
    void theMemberDressesTheirCollection() throws Exception {
        var dresser = member("pcol-dresser");
        long post = write(dresser, everyone, "꾸민 모음의 글", "꾸민 모음의 본문");
        put(dresser, everyone, post);
        open(dresser, true);
        var address = address("pcol-dresser");

        assertThat(page(dresser, address)).contains("pc-tiles", "data-theme=\"javaboard\"").doesNotContain("data-palette", "/site-ui/themes");
        assertThat(page(dresser, LOOK)).as("every theme to pick from, in its colours").contains("/site-ui/themes");
        submitForm(dresser, LOOK, MINE + "/style", Map.of("style", "MAGAZINE"));
        submitForm(dresser, LOOK, MINE + "/theme", Map.of("theme", "nord"));
        assertThat(page(browser(), address)).contains("pc-magazine", "data-theme=\"nord\"", "/site-ui/themes");
        submitForm(dresser, LOOK, MINE + "/style", Map.of("style", "LIST"));
        assertThat(page(browser(), address)).contains("pc-list");
        assertThat(submitForm(dresser, LOOK, MINE + "/theme", Map.of("theme", "no-such")).statusCode()).isEqualTo(400);

        var imported = importCode(dresser, "--color-base-100: #ffffff; --color-base-content: #eeeeee; --color-primary: #336699;");
        assertThat(imported).contains("글자색만 진하게 고쳤습니다", "가져온 색 그대로", "모음 미리보기", "?palette=");
        var colors = imported.replaceFirst("(?s).*name=\"colors\" value=\"([0-9a-f-]+)\".*", "$1");
        assertThat(page(dresser, address + "?palette=" + colors)).contains("아직 저장하지 않았습니다", "data-palette=\"" + colors + "\"");
        assertThat(page(browser(), address + "?palette=" + colors)).as("others do not see a preview").doesNotContain("data-palette");
        submitForm(dresser, LOOK, MINE + "/theme/colors", Map.of("colors", colors));
        assertThat(page(browser(), address)).contains("data-palette=\"" + colors + "\"", "/moum/theme?c=" + colors);
        assertThat(get(browser(), "/moum/theme?c=" + colors).body()).contains("--jb-primary:#336699");
        assertThat(page(dresser, LOOK)).contains("value=\"imported\"", "pc-preview-window");
        submitForm(dresser, LOOK, MINE + "/theme", Map.of("theme", ""));
        assertThat(page(browser(), address)).doesNotContain("data-palette");

        assertThat(importCode(dresser, "nothing here")).contains("테마 색을 찾지 못했습니다");
        var refused = submitForm(dresser, LOOK, MINE + "/theme/address", Map.of("url", "https://daisyui.com/theme-generator/"));
        assertThat(page(dresser, location(refused).replaceFirst("#.*", ""))).contains("tweakcn.com의 테마 주소만 됩니다");

        picture(dresser, "logo", "logo.png", png(80, 80));
        picture(dresser, "banner", "banner.png", png(1200, 300));
        var shown = page(browser(), address);
        assertThat(shown).contains("pc-logo", "pc-banner", "og:image");
        var logo = shown.replaceFirst("(?s).*class=\"pc-logo\" src=\"([^\"]+)\".*", "$1");
        assertThat(get(browser(), logo).headers().firstValue("Content-Type")).contains("image/png");
        assertThat(picture(dresser, "logo", "logo.png", "not a picture".getBytes())).contains("picture-problem");
        picture(dresser, "logo", "logo.png", png(60, 60));
        assertThat(get(browser(), logo).statusCode()).as("replaced").isEqualTo(404);
        submitForm(dresser, LOOK, MINE + "/pictures/logo/delete", Map.of());
        assertThat(page(browser(), address)).contains("pc-banner").doesNotContain("pc-logo");

        open(dresser, false);
        assertThat(get(browser(), address).statusCode()).isEqualTo(404);
        assertThat(page(dresser, address)).contains("닫힌 모음입니다", "꾸민 모음의 글");
        open(dresser, true);
        assertThat(page(browser(), address)).contains("pc-list", "pc-banner", "꾸민 모음의 글");
    }

    private String importCode(HttpClient client, String code) throws Exception {
        var sent = submitForm(client, LOOK, MINE + "/theme/code", Map.of("code", code));
        return page(client, location(sent).replaceFirst("#.*", ""));
    }

    private String picture(HttpClient client, String kind, String name, byte[] content) throws Exception {
        var sent = submitMultipart(client, LOOK, MINE + "/pictures/" + kind, Map.of(),
                List.of(new Part("file", name, "image/png", content)));
        return page(client, location(sent).replaceFirst("#.*", ""));
    }

    @Test
    void theFooterStandsUnderPostsOpenedFromTheCollectionOnly() throws Exception {
        var writer = member("pcol-footer");
        long first = write(writer, everyone, "꼬리말 첫 글", "첫 글 본문");
        long second = write(writer, everyone, "꼬리말 둘째 글", "둘째 글 본문");
        put(writer, everyone, first);
        put(writer, everyone, second);
        open(writer, true);
        var address = address("pcol-footer");
        assertThat(location(submitForm(writer, LOOK, MINE + "/footer", Map.of("content", "집에서 서버를 굴립니다"))))
                .isEqualTo(LOOK + "#footer");

        var opened = page(browser(), address + "/" + second);
        assertThat(opened).contains("collection-footer", "둘째 글 본문", "모음으로", "게시판에서 보기",
                        "<link rel=\"canonical\" href=\"http://localhost:" + port + post(everyone, second) + "\"")
                .satisfies(inOrder("둘째 글 본문", "집에서 서버를 굴립니다", "모음의 다음 글", "꼬리말 첫 글"));
        assertThat(page(browser(), address + "/" + first)).contains("집에서 서버를 굴립니다").doesNotContain("모음의 다음 글");
        assertThat(page(browser(), post(everyone, second))).doesNotContain("집에서 서버를 굴립니다");

        var tooLong = submitForm(writer, LOOK, MINE + "/footer", Map.of("content", "가".repeat(1001)));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("꼬리말은 1000자까지 쓸 수 있습니다.", "가가가가");
        assertThat(page(browser(), address + "/" + second)).as("the old one stays").contains("집에서 서버를 굴립니다");

        submitForm(writer, LOOK, MINE + "/footer", Map.of("content", " "));
        assertThat(page(browser(), address + "/" + second)).doesNotContain("collection-footer");
    }

    @Test
    void aQuestionOpensFromTheCollectionWithoutWhatItsBoardAdds() throws Exception {
        var asking = collected(groupRepository.findById(everyone.getGroup().getId()).orElseThrow(), "pcol_qna", "모음 질문");
        jdbcTemplate.update("UPDATE boards SET skin = 'qna' WHERE id = ?", asking.getId());
        var writer = member("pcol-asker");
        long question = write(writer, asking, "모음에 넣은 질문", "질문 본문");
        submitForm(member("pcol-other"), post(asking, question), post(asking, question) + "/comments", Map.of("content", "답변 댓글"));
        assertThat(page(writer, post(asking, question))).contains("qna-choose-button");
        put(writer, asking, question);
        open(writer, true);
        for (var reader : List.of(writer, member("pcol-other"))) {
            assertThat(page(reader, address("pcol-asker") + "/" + question)).contains("질문 본문", "답변 댓글").doesNotContain("qna-choose-button");
        }
    }

    /** The chosen answer under the question is a comment too: for members while the question is in an open collection. */
    @Test
    void theChosenAnswerOfAQuestionInACollectionIsForMembers() throws Exception {
        var asking = collected(groupRepository.findById(everyone.getGroup().getId()).orElseThrow(), "pcol_chosen", "모음 채택 질문");
        jdbcTemplate.update("UPDATE boards SET skin = 'qna' WHERE id = ?", asking.getId());
        var writer = member("pcol-chooser");
        var question = post(asking, write(writer, asking, "채택한 질문", "채택한 질문 본문"));
        long id = Long.parseLong(question.substring(question.lastIndexOf('/') + 1));
        submitForm(member("pcol-other"), question, question + "/comments", Map.of("content", "채택될 답변"));
        var answer = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ?", Long.class, id);
        submitForm(writer, question, question + "/answer", Map.of("commentId", String.valueOf(answer)));
        assertThat(page(browser(), question)).as("in no collection").contains("id=\"qna-answer-title\"", "채택될 답변");

        put(writer, asking, id);
        open(writer, true);
        assertThat(page(browser(), question)).contains("채택한 질문 본문", "로그인하면").doesNotContain("id=\"qna-answer-title\"", "채택될 답변");
        assertThat(page(member("pcol-other"), question)).contains("id=\"qna-answer-title\"", "채택될 답변");
        open(writer, false);
        assertThat(page(browser(), question)).as("closed: as the board has it").contains("채택될 답변");
    }
}
