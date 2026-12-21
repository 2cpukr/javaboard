package com.javaboard.controller.wordfilter;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.AttendancePoints;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.domain.poll.Poll;
import com.javaboard.domain.poll.PollResultVisibility;
import com.javaboard.domain.poll.PollSettings;
import com.javaboard.repository.attachment.ArticleAttachmentRepository;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.repository.member.MemberBioRepository;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import com.jayway.jsonpath.JsonPath;
import com.javaboard.service.search.BoardSearchLogs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Banned words: administrators keep the lists; posts, comments and messages with a content-list word are sent back
 * with the word named and the text kept; nicknames are checked against their own list only (e.g. "관리자", which posts
 * may use; content words are fine in nicknames); allowed words are exceptions. Attendance greetings are checked like
 * post titles. Board and site searches are checked against the search list only.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WordFilterWebTest extends BoardWebTest {

    private static final String API = "/api/admin/word-filter";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private BoardSearchLogs searchLogs;

    @Autowired
    private WordFilter wordFilter;

    @Autowired private com.javaboard.repository.board.ArticleRepository articleRepository;
    @Autowired private ArticleAttachmentRepository attachments;
    @Autowired private PollRepository polls;
    @Autowired private MemberBioRepository bios;
    @Autowired private AttendanceCheckRepository checks;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("wf-writer", "금지어작성자", "wf-reader", "금지어독자", "wf-legacy", "옛관리자", "wf-greeter", "금지어덕담"));
        jdbcTemplate.update("UPDATE user_profiles SET email = CONCAT(nickname, '@example.com')");
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("wf-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("wf-no-menu", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        board = board(openGroup("wf_group", "금지어 그룹"), "wf_free", "금지어 자유", true);
    }

    @AfterEach
    void restoreLists() {
        for (var list : WordFilterList.values()) {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", list.defaultWords(),
                    list.settingKey());
            settingCache.onSaved(new SiteSettingChangedEvent(list.settingKey()));
        }
    }

    private void lists(String content, String allowed) throws Exception {
        var body = """
                {"lists":{"content":%s,"allowed":%s}}""".formatted(json(content), json(allowed));
        var saved = sendJson("PUT", API, "wf-admin", PASSWORD, body);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    }

    private static String json(String text) {
        return "\"" + text.replace("\n", "\\n") + "\"";
    }

    private static Map<String, Object> profile(String nickname, String email) {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("nickname", nickname);
        fields.put("email", email);
        fields.put("newPassword", "");
        fields.put("newPasswordConfirm", "");
        fields.put("currentPassword", PASSWORD);
        return fields;
    }

    @Test
    void administratorsKeepTheListsAndSavingIsAuditedWithoutTheWords() throws Exception {
        var saved = sendJson("PUT", API, "wf-admin", PASSWORD, """
                {"lists":{"content":" 병신 \\n병 신, 지랄\\n\\n","allowed":"시발점"}}""");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        var json = JsonPath.parse(saved.body());
        assertThat(json.read("$[?(@.id=='content')].words", List.class)).containsExactly("병신\n지랄");
        assertThat(json.read("$[?(@.id=='content')].count", List.class)).containsExactly(2);
        assertThat(json.read("$[?(@.id=='nickname')].words", List.class).getFirst().toString()).contains("관리자", "admin");
        var audit = lastAudit("SITE_SETTING_UPDATE");
        assertThat(audit.get("target_id").toString()).startsWith("word_filter.");
        assertThat(String.valueOf(audit.get("detail"))).doesNotContain("병신", "지랄", "시발점");

        assertThat(send(request(API, "wf-admin", PASSWORD).GET()).body()).contains("병신\\n지랄", "시발점");
        var admin = browser();
        login(admin, "wf-admin", PASSWORD);
        assertThat(page(admin, "/admin/word-filter")).contains("금지어 관리", "id=\"words-content\"", "병신\n지랄");

        var invalid = sendJson("PUT", API, "wf-admin", PASSWORD, """
                {"lists":{"content":"정상\\n!!!"}}""");
        assertProblemAt(invalid, 400, API);
        assertThat(invalid.body()).contains("글·댓글·쪽지·덕담 금지어: 글자나 숫자가 없는 단어");
        assertProblemAt(sendJson("PUT", API, "wf-admin", PASSWORD, "{\"lists\":{\"unknown\":\"a\"}}"), 400, API);
        assertThat(wordFilter.words(WordFilterList.CONTENT)).containsExactly("병신", "지랄");

        assertThat(sendJson("PUT", API, "wf-no-menu", PASSWORD, "{\"lists\":{\"content\":\"\"}}").statusCode()).isEqualTo(403);
        assertThat(sendJson("PUT", API, "wf-admin", PASSWORD, "{\"lists\":{\"content\":\"\"}}").statusCode()).isEqualTo(200);
    }

    @Test
    void searchesWithASearchListWordAreNotRunAndOnlyThatListApplies() throws Exception {
        var saved = sendJson("PUT", API, "wf-admin", PASSWORD, """
                {"lists":{"search":"토토","content":"병신","allowed":"토토로"}}""");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        var writer = confirmedMember("wf-writer");
        write(writer, board, "토토 사이트 이야기", "토토로 영화와 관리자 공지");
        write(writer, board, "다른 글", "검색어 없음");
        searchLogs.flush();
        var logs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs", Long.class);

        var anyone = browser();
        for (var query : new String[]{"토토", "토 토", "TOTO 토.토"}) {
            var list = page(anyone, "/boards/wf_free?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
            assertThat(list).as(query).contains("검색할 수 없는 단어가 들어 있습니다: 토토", "다른 글")
                    .doesNotContain("검색 결과");
            var site = page(anyone, "/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
            assertThat(site).as(query).contains("검색할 수 없는 단어가 들어 있습니다: 토토")
                    .doesNotContain("토토 사이트 이야기", "검색된 글이 없습니다.");
        }
        searchLogs.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs", Long.class)).as("refused searches are not logged")
                .isEqualTo(logs);

        // An allowed word is an exception; the content and nickname lists do not apply to searches.
        for (var query : new String[]{"토토로", "병신아", "관리자"}) {
            var encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
            assertThat(page(anyone, "/boards/wf_free?q=" + encoded)).as(query).contains("검색 결과")
                    .doesNotContain("검색할 수 없는 단어가 들어 있습니다");
            assertThat(page(anyone, "/search?q=" + encoded)).as(query).doesNotContain("검색할 수 없는 단어가 들어 있습니다");
        }
        assertThat(page(anyone, "/search?q=" + URLEncoder.encode("토토로", StandardCharsets.UTF_8))).contains("토토 사이트 이야기");
        searchLogs.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs", Long.class)).isEqualTo(logs + 7);

        // Writing is not checked against the search list.
        write(writer, board, "토토 두 번째", "본문");
    }

    @Test
    void postsAndCommentsWithABannedWordAreSentBackWithTheTextKept() throws Exception {
        lists("병신", "시발점");
        var writer = confirmedMember("wf-writer");
        var path = "/boards/wf_free/write";
        var refused = submitForm(writer, path, path, fields("제목은 괜찮음", "이런 개병 신 같은", false));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("금지어가 들어 있어 저장할 수 없습니다: 병신", "이런 개병 신 같은", "value=\"제목은 괜찮음\"");
        var title = submitForm(writer, path, path, fields("병.신 제목", "본문", false));
        assertThat(title.body()).contains("금지어가 들어 있어 저장할 수 없습니다: 병신", "id=\"title-error\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Integer.class,
                board.getId())).isZero();

        long article = write(writer, board, "관리자 공지 같은 글", "시발점에서 출발합니다");
        var reader = confirmedMember("wf-reader");
        var postPath = "/boards/wf_free/" + article;
        var comment = submitForm(reader, postPath, postPath + "/comments", Map.of("content", "ㅋㅋ 병신"));
        assertThat(location(comment)).endsWith("#comment-form");
        assertThat(page(reader, postPath)).contains("금지어가 들어 있어 저장할 수 없습니다: 병신", "ㅋㅋ 병신");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?",
                Integer.class, article)).isZero();

        var edit = postPath + "/edit";
        assertThat(submitForm(writer, edit, edit, fields("고친 제목", "고친 병신", false)).body())
                .contains("금지어가 들어 있어 저장할 수 없습니다: 병신");
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM articles WHERE id = ?", String.class, article))
                .isEqualTo("시발점에서 출발합니다");
    }

    @Test
    void attendanceGreetingsWithABannedWordAreSentBackLikePostTitles() throws Exception {
        lists("병신", "시발점");
        var length = "UPDATE site_settings SET setting_value = ? WHERE setting_key = 'attendance.greeting_length'";
        var before = jdbcTemplate.queryForObject(
                "SELECT setting_value FROM site_settings WHERE setting_key = 'attendance.greeting_length'", String.class);
        var points = "UPDATE site_settings SET setting_value = ? WHERE setting_key = 'point.enabled'";
        var pointsBefore = jdbcTemplate.queryForObject(
                "SELECT setting_value FROM site_settings WHERE setting_key = 'point.enabled'", String.class);
        jdbcTemplate.update(length, "20");
        jdbcTemplate.update(points, "true");
        try {
            greetings();
        } finally {
            jdbcTemplate.update(length, before);
            jdbcTemplate.update(points, pointsBefore);
            // Other classes in this context count today's arrivals from the first.
            jdbcTemplate.update("DELETE FROM attendance_checks WHERE user_id = (SELECT id FROM users WHERE username = 'wf-greeter')");
        }
    }

    private void greetings() throws Exception {
        var greeter = confirmedMember("wf-greeter");
        var refused = submitForm(greeter, "/attendance", "/attendance", Map.of("greeting", "오늘도 병.신"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("금지어가 들어 있어 저장할 수 없습니다: 병신", "value=\"오늘도 병.신\"",
                "attendance-form");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_checks c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = 'wf-greeter'", Integer.class)).isZero();
        assertThat(location(submitForm(greeter, "/attendance", "/attendance", Map.of("greeting", "시발점에서 출발"))))
                .as("an allowed word is fine").isEqualTo("/attendance?attended");
    }

    @Test
    void messagesWithABannedWordAreSentBackButNicknameWordsAreFine() throws Exception {
        lists("지랄", "");
        var writer = confirmedMember("wf-writer");
        var refused = submitForm(writer, "/messages/write", "/messages/write",
                Map.of("recipients", "금지어독자", "title", "안녕", "content", "지 랄 하네"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("금지어가 들어 있어 저장할 수 없습니다: 지랄", "지 랄 하네");
        var sent = submitForm(writer, "/messages/write", "/messages/write",
                Map.of("recipients", "금지어독자", "title", "관리자에게 문의", "content", "admin 계정 문의"));
        assertThat(location(sent)).isEqualTo("/messages/sent?sent=1");
        jdbcTemplate.update("DELETE FROM messages");
    }

    @Test
    void nicknamesAreCheckedAgainstTheirOwnListOnly() throws Exception {
        lists("병신", "badminton");
        for (var nickname : List.of("관리자1", "진짜 운영자", "ADMIN_kim")) {
            var fields = signUpFields("wf-new", PASSWORD, nickname, "wf-new@example.com");
            var refused = submitForm(browser(), "/register", "/register", fields);
            assertThat(refused.statusCode()).as(nickname).isEqualTo(200);
            assertThat(refused.body()).as(nickname).contains("닉네임에 쓸 수 없는 단어가 들어 있습니다:", "id=\"nickname-error\"");
        }
        assertThat(userRepository.findByUsername("wf-new")).isEmpty();

        // A word of the posts, comments and messages list is not checked in nicknames.
        var contentWord = signUpFields("wf-content-nick", PASSWORD, "병신이", "wf-content-nick@example.com");
        assertThat(location(submitForm(browser(), "/register", "/register", contentWord))).isEqualTo("/login?registered");

        var writer = confirmedMember("wf-writer");
        assertThat(submitForm(writer, "/my/profile/edit", "/my/profile", profile("운영진 김씨", "금지어작성자@example.com")).body())
                .contains("닉네임에 쓸 수 없는 단어가 들어 있습니다: 운영진");
        assertThat(location(submitForm(writer, "/my/profile/edit", "/my/profile", profile("badminton왕", "금지어작성자@example.com"))))
                .as("allowed word").isEqualTo("/my/profile/edit?updated");

        // A nickname that became banned later does not stop other changes.
        var legacy = confirmedMember("wf-legacy");
        assertThat(location(submitForm(legacy, "/my/profile/edit", "/my/profile", profile("옛관리자", "new-legacy@example.com"))))
                .isEqualTo("/my/profile/edit?updated");
    }

    @Test
    void administratorsFindTheWordsTheyTypeInWhatIsAlreadySavedWithoutChangingIt() throws Exception {
        var scanBoard = board(openGroup("wf_scan_group", "찾기 그룹"), "wf_scan", "단어 찾기", true);
        var writer = confirmedMember("wf-writer");
        long clean = write(writer, scanBoard, "깨끗한 글", "아무 문제 없는 본문");
        long inText = write(writer, scanBoard, "평범한 제목", "앞쪽 이야기가 아주 길게 길게 계속해서 끝없이 이어지다가 참외 장.수 라는 말이 나오고 뒤쪽 이야기도 아주 길게 길게 계속해서 끝없이 이어집니다");
        long inTitle = write(writer, scanBoard, "참외장수 모집", "본문은 평범합니다");
        var postPath = "/boards/wf_scan/" + clean;
        var reader = confirmedMember("wf-reader");
        submitForm(reader, postPath, postPath + "/comments", Map.of("content", "댓글에도 참외장수"));
        var commentId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?",
                Long.class, clean);
        var post = articleRepository.findById(clean).orElseThrow();
        post.useExtras(post.getExtras().with(Map.of(ExtraColumn.TEXT_2, "참외장수 직거래")));
        articleRepository.save(post);
        attachments.save(new ArticleAttachment(scanBoard.getId(), clean, 0,
                new StoredFile("stored-wf", "참외장수.png", 1, null, null, null, null)));
        var now = Instant.now();
        var poll = new Poll(scanBoard.getId(), clean, new PollSettings("좋아하는 과일", now, now, 1, PollResultVisibility.ALWAYS));
        poll.addOptions(List.of("사과", "참외장수 추천"));
        polls.save(poll);
        var writerAccount = userRepository.findByUsername("wf-writer").orElseThrow();
        var bio = new MemberBio(writerAccount.getId());
        bio.change("안녕하세요", true);
        bio.changeSignature("참외장수 문의");
        bios.save(bio);
        confirmedMember("wf-greeter");
        checks.save(new AttendanceCheck(userRepository.findByUsername("wf-greeter").orElseThrow(), LocalDate.of(2026, 12, 1),
                "greeting", "참외장수 출석합니다", new AttendancePoints(9, 0, 1, 1, 1, 0, 1, 0)));
        // The banned-word lists play no part: "참외장수" is not banned, and the allowed list does not hide it.
        lists("", "참외장수씨앗");
        try {
            var found = scan("참외장수, 금지어독자", "[\"article-title\",\"article-content\",\"article-extras\","
                    + "\"attachment\",\"comment\",\"poll\",\"nickname\",\"bio\",\"greeting\"]");
            var json = JsonPath.parse(found);
            assertThat(json.read("$.words", String.class)).isEqualTo("참외장수, 금지어독자");
            assertThat(json.read("$.looked[*].label", List.class)).containsExactly("글 제목", "글 내용", "글 추가 칸",
                    "첨부 파일 이름", "댓글", "투표", "닉네임", "자기소개·서명", "덕담");
            assertThat(json.read("$.full", Boolean.class)).isFalse();
            assertThat(json.read("$.failure", String.class)).isNull();
            assertThat(json.read("$.hits[?(@.kind=='글 제목')].link", List.class)).containsExactly("/boards/wf_scan/" + inTitle);
            assertThat(json.read("$.hits[?(@.kind=='글 내용')].link", List.class)).containsExactly("/boards/wf_scan/" + inText);
            assertThat(json.read("$.hits[?(@.kind=='글 내용')].title", List.class)).containsExactly("평범한 제목");
            assertThat(json.read("$.hits[?(@.kind=='글 내용')].found", List.class)).containsExactly("참외 장.수");
            assertThat(json.read("$.hits[?(@.kind=='글 내용')].word", List.class)).containsExactly("참외장수");
            assertThat(json.read("$.hits[?(@.kind=='글 내용')].before", List.class).getFirst().toString()).startsWith("…");
            assertThat(json.read("$.hits[?(@.kind=='글 추가 칸')].link", List.class)).containsExactly(postPath);
            assertThat(json.read("$.hits[?(@.kind=='첨부 파일 이름')].link", List.class)).containsExactly(postPath);
            assertThat(json.read("$.hits[?(@.kind=='댓글')].link", List.class))
                    .containsExactly(postPath + "#comment-" + commentId);
            assertThat(json.read("$.hits[?(@.kind=='댓글')].place", List.class)).containsExactly("단어 찾기");
            assertThat(json.read("$.hits[?(@.kind=='투표')].found", List.class)).containsExactly("참외장수");
            assertThat(json.read("$.hits[?(@.kind=='닉네임')].title", List.class)).containsExactly("금지어독자");
            assertThat(json.read("$.hits[?(@.kind=='자기소개·서명')].found", List.class)).containsExactly("참외장수");
            assertThat(json.read("$.hits[?(@.kind=='덕담')].title", List.class)).containsExactly("금지어덕담");
            assertThat(json.read("$.hits[?(@.kind=='덕담')].link", List.class).getFirst().toString()).startsWith("/attendance?date=");

            var onlyTitles = JsonPath.parse(scan("참외장수", "[\"article-title\"]"));
            assertThat(onlyTitles.read("$.looked[*].label", List.class)).containsExactly("글 제목");
            assertThat(onlyTitles.read("$.hits[*].kind", List.class)).containsOnly("글 제목");
            assertThat(jdbcTemplate.queryForObject("SELECT content FROM articles WHERE id = ?", String.class, inText))
                    .contains("참외 장.수");
        } finally {
            jdbcTemplate.update("DELETE FROM attendance_checks WHERE user_id = (SELECT id FROM users WHERE username = 'wf-greeter')");
            bios.deleteById(writerAccount.getId());
        }

        var kinds = "\"kinds\":[\"comment\"]";
        assertProblemAt(sendJson("POST", API + "/scan", "wf-admin", PASSWORD, "{\"words\":\" , \"," + kinds + "}"), 400, API + "/scan");
        assertProblemAt(sendJson("POST", API + "/scan", "wf-admin", PASSWORD, "{\"words\":\"참\"," + kinds + "}"), 400, API + "/scan");
        assertProblemAt(sendJson("POST", API + "/scan", "wf-admin", PASSWORD,
                "{\"words\":\"가가,나나,다다,라라,마마,바바,사사,아아,자자,차차,카카\"," + kinds + "}"), 400, API + "/scan");
        assertProblemAt(sendJson("POST", API + "/scan", "wf-admin", PASSWORD, "{\"words\":\"참외\",\"kinds\":[]}"), 400, API + "/scan");
        assertProblemAt(sendJson("POST", API + "/scan", "wf-admin", PASSWORD, "{\"words\":\"참외\",\"kinds\":[\"message\"]}"), 400,
                API + "/scan");
        assertThat(sendJson("POST", API + "/scan", "wf-no-menu", PASSWORD, "{\"words\":\"참외\"," + kinds + "}").statusCode())
                .isEqualTo(403);
        assertThat(send(request(API + "/scan", "wf-no-menu", PASSWORD).GET()).statusCode()).isEqualTo(403);
        var admin = browser();
        login(admin, "wf-admin", PASSWORD);
        assertThat(page(admin, "/admin/word-filter")).contains("이미 저장된 글·댓글·닉네임에서 찾기", "name=\"words\"",
                "value=\"article-title\"", "value=\"article-content\"", "value=\"greeting\"", "찾은 단어");
    }

    /** Starts a search for the words in the given kinds (a JSON array) and waits until it is done; its last state. */
    private String scan(String words, String kinds) throws Exception {
        var started = sendJson("POST", API + "/scan", "wf-admin", PASSWORD, "{\"words\":" + json(words) + ",\"kinds\":" + kinds + "}");
        assertThat(started.statusCode()).as(started.body()).isEqualTo(202);
        for (var tries = 0; tries < 100; tries++) {
            var status = send(request(API + "/scan", "wf-admin", PASSWORD).GET());
            assertThat(status.statusCode()).as(status.body()).isEqualTo(200);
            if (!JsonPath.parse(status.body()).read("$.running", Boolean.class)) {
                return status.body();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("The word scan did not finish");
    }
}
