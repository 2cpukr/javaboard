package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.inquiry.GuestInquiryRetention;
import com.javaboard.service.board.skin.BoardSkinChoices;
import com.javaboard.service.board.inquiry.GuestInquiryFinder;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.request.RequestKeys;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 상담 문의 (skin "guest_inquiry"): visitors ask through the board's own form (title, name, contact, text, consent) and
 * never see the question again; managers read it with the name shown in part as "(비회원)" (InquiryPersonalInfoSecurityTest); the consent is kept in the post and
 * nothing personal goes to the audit log; old questions are deleted after the board's retention. Usernames start with
 * "giq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GuestInquiryTest extends BoardWebTest {

    private static final String LIST = "/boards/giq_desk";
    private static final String FORM = LIST + "/" + GuestInquiryBoardSkin.FORM;
    private static final String POLICY = "policy.inquiry";
    private static final String MINE = FORM + "/mine";
    private static final String PASSWORD = "giq-pass1";

    @Autowired
    private SiteSettingRepository settings;
    @Autowired
    private GuestInquiryRetention retention;
    @Autowired
    private BoardSkinChoices skinChoices;

    private Board desk;

    @BeforeAll
    void seed() {
        members(Map.of("giq-member", "문의회원", "giq-manager", "상담받는이"));
        BoardGroup group = openGroup("giq_group", "문의 그룹");
        desk = board(group, "giq_desk", "상담 문의", true);
        grantDefaults("BOARD", desk.getId());
        allow("BOARD", desk.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "1");
        allow("BOARD", desk.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("giq-manager"));
        jdbcTemplate.update("UPDATE boards SET skin = ?, secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                GuestInquiryBoardSkin.ID, desk.getId());
    }

    @BeforeEach
    void consentWritten() {
        consentText("상담 문의에 답하려고 이름과 연락처를 받습니다.");
    }

    /** Visitor posts count toward the all-visitors writing limit of every class sharing this context. */
    @AfterEach
    void forgetVisitorPosts() {
        jdbcTemplate.update("DELETE FROM board_audit_logs WHERE board_id = ? AND user_id IS NULL", desk.getId());
    }

    private void consentText(String text) {
        transactionTemplate.executeWithoutResult(status -> {
            var setting = settings.findById(POLICY).orElseGet(() -> new SiteSetting(POLICY, text, "STRING", null));
            setting.setSettingValue(text);
            settings.save(setting);
        });
    }

    private static Map<String, String> inquiry(String title, String name, String contact, boolean agree) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("title", title);
        fields.put("extras[name]", name);
        fields.put("extras[contact]", contact);
        fields.put("content", "상담을 받고 싶습니다.");
        fields.put("password", PASSWORD);
        if (agree) {
            fields.put("agreeInquiry", "true");
        }
        return fields;
    }

    private long count() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Long.class, desk.getId());
    }

    private Map<String, Object> last() {
        return jdbcTemplate.queryForMap("SELECT * FROM articles WHERE board_id = ? ORDER BY id DESC LIMIT 1", desk.getId());
    }

    @Test
    void aVisitorAsksAndOnlyManagersReadIt() throws Exception {
        var visitor = browser();
        assertThat(page(visitor, FORM)).contains("name=\"extras[name]\"", "name=\"extras[contact]\"", "agreeInquiry",
                "/site-ui/consent", "id=\"website\"");
        assertThat(location(submitForm(visitor, FORM, FORM, inquiry("가입 상담", "홍길동", "010-1234-5678", true))))
                .isEqualTo(FORM + "?sent");
        assertThat(page(visitor, FORM + "?sent")).contains("문의가 접수되었습니다").doesNotContain("홍길동", "name=\"title\"");

        var stored = last();
        assertThat(stored.get("AUTHOR_ID")).isNull();
        assertThat(stored).containsEntry("IS_SECRET", true).containsEntry("EXTRA_1", "홍길동")
                .containsEntry("EXTRA_2", "010-1234-5678");
        assertThat((String) stored.get("EXTRA_3")).startsWith("agreed=").contains(", policy=");
        var id = ((Number) stored.get("ID")).longValue();

        assertThat(location(get(visitor, LIST))).isEqualTo(FORM);
        assertThat(get(visitor, LIST + "/" + id).statusCode()).isNotEqualTo(200);
        assertThat(page(member("giq-member"), LIST)).doesNotContain("가입 상담");

        // The board's manager is told, with the title but not who asked.
        var told = jdbcTemplate.queryForMap("SELECT * FROM notifications WHERE notification_type = 'INQUIRY' "
                + "AND target_id = ?", id);
        assertThat(((Number) told.get("USER_ID")).longValue()).isEqualTo(Long.parseLong(userId("giq-manager")));
        assertThat(told.get("ACTOR_ID")).isNull();
        assertThat(told).containsEntry("LINK", LIST + "/" + id);
        var manager = member("giq-manager");
        assertThat(page(manager, "/notifications")).contains("새 문의", "가 들어왔습니다.", "가입 상담")
                .doesNotContain("홍길동");
        assertThat(page(manager, LIST)).contains("가입 상담", MemberMask.nickname("홍길동") + " (비회원)").doesNotContain("홍길동");
        assertThat(page(manager, LIST + "/" + id)).contains("010-****-5678", "개인정보 보기")
                .doesNotContain("홍길동", "010-1234-5678", "edit-link", "/reply\"");

        var audit = lastAudit("ARTICLE_CREATE");
        assertThat(audit).containsEntry("TARGET_ID", String.valueOf(id));
        assertThat(audit.get("USER_ID")).isNull();
        assertThat((String) audit.get("DETAIL")).contains("visitor=true").doesNotContain("홍길동", "010-1234-5678");
    }

    @Test
    void refusedFormsComeBackAndRobotsAreDropped() throws Exception {
        var visitor = browser();
        long before = count();
        var noConsent = submitForm(visitor, FORM, FORM, inquiry("동의 없음", "김철수", "010-1111-2222", false));
        assertThat(noConsent.statusCode()).isEqualTo(200);
        assertThat(noConsent.body()).contains("agreeInquiry-error", "value=\"김철수\"");

        var badContact = submitForm(visitor, FORM, FORM, inquiry("연락처 틀림", "김철수", "연락주세요", true));
        assertThat(badContact.statusCode()).isEqualTo(200);
        assertThat(badContact.body()).contains("extra-contact-error", "010-1234-5678 또는 name@example.com");

        var robot = inquiry("광고", "봇", "bot@example.com", true);
        robot.put("website", "http://spam.example");
        assertThat(location(submitForm(visitor, FORM, FORM, robot))).isEqualTo(FORM + "?sent");
        assertThat(count()).isEqualTo(before);

        assertThat(location(submitForm(visitor, FORM, FORM, inquiry("메일 문의", "이영희", "younghee@example.com", true))))
                .isEqualTo(FORM + "?sent");
        assertThat(count()).isEqualTo(before + 1);
    }

    @Test
    void withoutTheConsentTextTheFormIsClosed() throws Exception {
        var visitor = browser();
        var open = page(visitor, FORM);
        consentText("");
        long before = count();
        assertThat(page(visitor, FORM)).contains("지금은 문의를 받을 수 없습니다").doesNotContain("name=\"title\"");
        assertThat(open).contains("name=\"title\"");
        var refused = submitForm(visitor, "/login", FORM,
                inquiry("닫힘", "박민수", "010-3333-4444", true));
        assertThat(refused.statusCode()).isNotIn(302, 303);
        assertThat(count()).isEqualTo(before);
    }

    @Test
    void aMemberStartsWithTheirNameAndSeesTheirOwnQuestion() throws Exception {
        var member = member("giq-member");
        assertThat(page(member, FORM)).contains("value=\"문의회원\"");
        assertThat(page(member, LIST)).contains("href=\"" + FORM + "\"").doesNotContain(LIST + "/write");
        assertThat(location(submitForm(member, FORM, FORM, inquiry("회원 문의", "문의회원", "010-5555-6666", true))))
                .isEqualTo(FORM + "?sent");
        var id = ((Number) last().get("ID")).longValue();
        assertThat(page(member, LIST)).contains("회원 문의").doesNotContain("(비회원)");
        assertThat(page(member, LIST + "/" + id)).contains("회원 문의").doesNotContain("edit-link");
        for (var path : new String[] {LIST + "/write", LIST + "/" + id + "/edit", LIST + "/" + id + "/reply"}) {
            assertThat(get(member, path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(get(member, "/boards/giq_group_none/" + GuestInquiryBoardSkin.FORM).statusCode()).isEqualTo(404);
    }

    @Test
    void aMembersQuestionWaitsAgainWhenTheyCommentAfterTheAnswer() throws Exception {
        var member = member("giq-member");
        var manager = member("giq-manager");
        submitForm(member, FORM, FORM, inquiry("다시 묻는 문의", "문의회원", "010-5555-6666", true));
        long id = ((Number) last().get("ID")).longValue();
        var question = LIST + "/" + id;
        submitForm(manager, question, question + "/comments", Map.of("content", "전화로 답해 드렸습니다"));
        assertThat(answerState(manager, desk, id)).isEqualTo("답변 완료");
        submitForm(member, question, question + "/comments", Map.of("content", "하나 더 궁금합니다"));
        assertThat(answerState(manager, desk, id)).isEqualTo("답변 대기");
        assertThat(jdbcTemplate.queryForList("SELECT summary FROM notifications WHERE notification_type = 'INQUIRY' AND target_id = ? "
                + "AND read_at IS NULL", String.class, id)).as("the answer was read of, the new comment is told")
                .containsExactly("답변을 받고 댓글을 남겼습니다.");

        assertThat(page(manager, question)).contains("답변 완료로");
        var comment = jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, id);
        submitForm(manager, question, question + "/settled", Map.of("commentId", String.valueOf(comment), "settled", "true"));
        assertThat(answerState(manager, desk, id)).as("it needed no answer").isEqualTo("답변 완료");
    }

    @Test
    void theSkinNeedsOwnListsAndSecretPosts() {
        var plain = new BoardSettings("문의", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true);
        assertThatThrownBy(() -> skinChoices.require(settings(plain, SecretMode.ALWAYS, ListScope.ALL)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("본인 글만");
        skinChoices.require(settings(plain, SecretMode.ALWAYS, ListScope.OWN));
    }

    private static BoardSettings settings(BoardSettings b, SecretMode secret, ListScope scope) {
        return new BoardSettings(b.name(), b.description(), b.pageRows(), b.deletedCommentDisplay(), b.sortOrder(),
                b.active(), b.voting(), b.reports(), b.polls(), b.attachments(), b.editor(), b.newMark(),
                GuestInquiryBoardSkin.ID, b.latestSkin(), b.scraps(), secret, scope, b.popular());
    }

    @Test
    void oldQuestionsAreDeletedAfterTheBoardsRetention() throws Exception {
        HttpClient visitor = browser();
        submitForm(visitor, FORM, FORM, inquiry("오래된 문의", "최고객", "010-7777-8888", true));
        long old = ((Number) last().get("ID")).longValue();
        submitForm(visitor, FORM, FORM, inquiry("새 문의", "최고객", "010-7777-8888", true));
        long fresh = ((Number) last().get("ID")).longValue();
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE id = ?",
                GuestInquiryBoardSkin.RETENTION_DAYS + "=30", desk.getId());
        jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(40))), old);

        var board = boardRepository.findById(desk.getId()).orElseThrow();
        assertThat(retention.removeExpired(board, Instant.now())).isGreaterThanOrEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Long.class, old)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Long.class, fresh)).isOne();
        jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", desk.getId());
    }

    @Test
    void postsTheBoardHadBeforeItBecameAnInquiryBoardAreKept() throws Exception {
        submitForm(browser(), FORM, FORM, inquiry("지난 문의", "박고객", "010-6666-5555", true));
        long inquiry = ((Number) last().get("ID")).longValue();
        long plain = oldPost(null);
        long otherSkin = oldPost("다른 스킨이 쓴 값");
        jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(400))), inquiry);

        var board = boardRepository.findById(desk.getId()).orElseThrow();
        assertThat(retention.removeExpired(board, Instant.now())).isOne();
        assertThat(jdbcTemplate.queryForList("SELECT id FROM articles WHERE id IN (?, ?, ?) ORDER BY id", Long.class,
                inquiry, plain, otherSkin)).containsExactly(plain, otherSkin);
    }

    /** A post 400 days old, as the board had them under another skin ({@code extra3}: a value that skin kept). */
    private long oldPost(String extra3) throws Exception {
        submitForm(browser(), FORM, FORM, inquiry("예전 자유 글", "박고객", "010-6666-5555", true));
        long id = ((Number) last().get("ID")).longValue();
        jdbcTemplate.update("UPDATE articles SET created_at = ?, extra_3 = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(400))), extra3, id);
        return id;
    }

    @Test
    void aVisitorNeedsAPasswordAndMembersAreNotAskedForOne() throws Exception {
        var visitor = browser();
        assertThat(page(visitor, FORM)).contains("name=\"password\"", "/contact/mine");
        assertThat(page(member("giq-member"), FORM)).doesNotContain("name=\"password\"");
        long before = count();
        var noPassword = inquiry("비밀번호 없음", "박비번", "010-2222-3333", true);
        noPassword.remove("password");
        var refused = submitForm(visitor, FORM, FORM, noPassword);
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("비밀번호는 8~64자로 입력하세요.");
        assertThat(count()).isEqualTo(before);

        submitForm(visitor, FORM, FORM, inquiry("비밀번호 있음", "박비번", "010-2222-3333", true));
        var id = ((Number) last().get("ID")).longValue();
        var hash = jdbcTemplate.queryForObject("SELECT password_hash FROM guest_inquiry_keys WHERE article_id = ?",
                String.class, id);
        assertThat(hash).isNotBlank().doesNotContain(PASSWORD);
    }

    @Test
    void aVisitorFindsChangesAndDeletesTheirQuestions() throws Exception {
        var asker = browser();
        submitForm(asker, FORM, FORM, inquiry("배송 문의", "정고객", "010-4444-5555", true));
        long waiting = ((Number) last().get("ID")).longValue();
        submitForm(asker, FORM, FORM, inquiry("환불 문의", "정고객", "010-4444-5555", true));
        long answered = ((Number) last().get("ID")).longValue();
        submitForm(member("giq-manager"), LIST + "/" + answered, LIST + "/" + answered + "/comments",
                Map.of("content", "환불해 드렸습니다"));

        // Someone else, or a wrong password, finds nothing and cannot open the questions.
        var stranger = browser();
        var wrong = submitForm(stranger, MINE, MINE, Map.of("contact", "010-4444-5555", "password", "wrong-pass"));
        assertThat(wrong.statusCode()).isEqualTo(200);
        assertThat(wrong.body()).contains("inquiry-not-found").doesNotContain("배송 문의");
        assertThat(get(stranger, MINE + "/" + waiting + "/edit").statusCode()).isEqualTo(404);
        assertThat(submitForm(stranger, MINE, MINE + "/" + waiting + "/delete", Map.of()).statusCode()).isEqualTo(404);

        var owner = browser();
        assertThat(location(submitForm(owner, MINE, MINE, Map.of("contact", "010-4444-5555", "password", PASSWORD))))
                .isEqualTo(MINE);
        var list = page(owner, MINE);
        assertThat(list).contains("배송 문의", "환불 문의", "답변 대기", "답변 완료",
                "/contact/mine/" + waiting + "/edit").doesNotContain("/contact/mine/" + answered + "/edit", "환불해 드렸습니다");

        // Before an answer the question can change; the name and contact stay.
        assertThat(page(owner, MINE + "/" + waiting + "/edit")).contains("배송 문의");
        assertThat(location(submitForm(owner, MINE + "/" + waiting + "/edit", MINE + "/" + waiting + "/edit",
                Map.of("title", "배송 날짜 문의", "content", "언제 오나요?")))).isEqualTo(MINE + "?saved");
        var changed = jdbcTemplate.queryForMap("SELECT * FROM articles WHERE id = ?", waiting);
        assertThat(changed).containsEntry("TITLE", "배송 날짜 문의").containsEntry("EXTRA_1", "정고객")
                .containsEntry("EXTRA_2", "010-4444-5555").containsEntry("IS_SECRET", true);
        assertThat(changed.get("AUTHOR_ID")).isNull();

        // After an answer it cannot change, but it can still be deleted, with its password.
        assertThat(get(owner, MINE + "/" + answered + "/edit").statusCode()).isEqualTo(409);
        assertThat(location(submitForm(owner, MINE, MINE + "/" + answered + "/delete", Map.of())))
                .isEqualTo(MINE + "?deleted");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Long.class, answered)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM guest_inquiry_keys WHERE article_id = ?",
                Long.class, answered)).isZero();
        assertThat(page(owner, MINE)).contains("배송 날짜 문의").doesNotContain("환불 문의");
        assertThat(lastAudit("ARTICLE_DELETE").get("USER_ID")).isNull();
    }

    @Test
    void theContactIsFoundHoweverItIsWritten() throws Exception {
        submitForm(browser(), FORM, FORM, inquiry("붙여 쓴 번호", "강하늘", "01077778888", true));
        submitForm(browser(), FORM, FORM, inquiry("줄 넣은 번호", "강하늘", "010-9999-0000", true));
        submitForm(browser(), FORM, FORM, inquiry("큰 글자 메일", "강하늘", "Ha-Neul@Example.com", true));
        for (var written : Map.of("010-7777-8888", "붙여 쓴 번호", "010 7777 8888", "붙여 쓴 번호", "01077778888", "붙여 쓴 번호",
                "01099990000", "줄 넣은 번호", "ha-neul@example.com", "큰 글자 메일", "HA-NEUL@EXAMPLE.COM", "큰 글자 메일").entrySet()) {
            var owner = browser();
            assertThat(location(submitForm(owner, MINE, MINE, Map.of("contact", written.getKey(), "password", PASSWORD))))
                    .as(written.getKey()).isEqualTo(MINE);
            assertThat(page(owner, MINE)).as(written.getKey()).contains(written.getValue());
        }
        var other = submitForm(browser(), MINE, MINE, Map.of("contact", "haneul@example.com", "password", PASSWORD));
        assertThat(other.body()).as("a hyphen in an email counts").contains("inquiry-not-found");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE extra_2 = 'Ha-Neul@Example.com'", Long.class))
                .as("kept as it was sent").isEqualTo(1);
    }

    @Test
    void wrongPasswordsLockTheContactForTheSetTime() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '3' WHERE setting_key = ?",
                GuestInquiryFinder.FAILURES_KEY);
        try {
            submitForm(browser(), FORM, FORM, inquiry("잠금 문의", "홍잠금", "lock-test@example.com", true));
            var guesser = browser();
            for (int i = 0; i < 3; i++) {
                var wrong = submitForm(guesser, MINE, MINE, Map.of("contact", "lock-test@example.com", "password", "wrong-" + i));
                assertThat(wrong.body()).as("try %d", i).contains(i < 2 ? "inquiry-not-found" : "inquiry-locked");
            }
            // Locked for the contact, from any address and even with the right password; other contacts are not.
            var owner = browser();
            var locked = submitForm(owner, MINE, MINE, Map.of("contact", "LOCK-TEST@example.com ", "password", PASSWORD));
            assertThat(locked.statusCode()).isEqualTo(200);
            assertThat(locked.body()).contains("inquiry-locked", "15분 뒤에 다시").doesNotContain("잠금 문의");
            var other = submitForm(owner, MINE, MINE, Map.of("contact", "someone-else@example.com", "password", PASSWORD));
            assertThat(other.body()).contains("inquiry-not-found").doesNotContain("inquiry-locked");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '5' WHERE setting_key = ?",
                    GuestInquiryFinder.FAILURES_KEY);
        }
    }

    @Test
    void aMemberAsksFromTheAppAndReadsTheAnswerThere() throws Exception {
        var api = "/api/v1/boards/giq_desk";
        var token = appToken("giq-member", BoardWebTest.PASSWORD);
        var form = appCall("GET", api + "/contact", token, null);
        assertThat(form.statusCode()).as(form.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(form.body(), "$.name")).isEqualTo("문의회원");
        assertThat((String) JsonPath.read(form.body(), "$.consent.content")).contains("이름과 연락처를 받습니다");

        long before = count();
        var fields = "\"title\":\"앱에서 문의\",\"name\":\"문의회원\",\"content\":\"앱에서 물어봅니다.\"";
        var noConsent = appCall("POST", api + "/contact", token, "{" + fields + ",\"contact\":\"010-1234-5678\"}");
        assertThat(noConsent.statusCode()).isEqualTo(400);
        assertThat(noConsent.body()).contains("agreeInquiry", "동의해야 문의할 수 있습니다");
        var badContact = appCall("POST", api + "/contact", token,
                "{" + fields + ",\"contact\":\"연락주세요\",\"agreeInquiry\":true}");
        assertThat(badContact.statusCode()).as(badContact.body()).isBetween(400, 409);
        assertThat(badContact.body()).contains("010-1234-5678 또는 name@example.com");
        assertThat(count()).isEqualTo(before);

        var sent = "{" + fields + ",\"contact\":\"010-1234-5678\",\"agreeInquiry\":true}";
        for (var time : List.of("first", "sent again")) {
            var answer = send(request(api + "/contact").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(RequestKeys.HEADER, "giq-app-inquiry-0001").POST(HttpRequest.BodyPublishers.ofString(sent)));
            assertThat(answer.statusCode()).as(time).isEqualTo(201);
        }
        assertThat(count()).as("kept once").isEqualTo(before + 1);
        var stored = last();
        assertThat(stored).containsEntry("IS_SECRET", true).containsEntry("EXTRA_2", "010-1234-5678");
        assertThat((String) stored.get("EXTRA_3")).startsWith("agreed=");

        var id = ((Number) stored.get("ID")).longValue();
        assertThat((String) JsonPath.read(appCall("GET", api + "/articles", token, null).body(), "$.badges." + id + ".text"))
                .isEqualTo("답변 대기");
        var manager = member("giq-manager");
        submitForm(manager, LIST + "/" + id, LIST + "/" + id + "/comments", Map.of("content", "앱으로 보는 답변"));
        var list = appCall("GET", api + "/articles", token, null).body();
        assertThat(list).contains("앱에서 문의");
        assertThat((String) JsonPath.read(list, "$.badges." + id + ".text")).isEqualTo("답변 완료");
        assertThat(appCall("GET", api + "/articles/" + id, token, null).body()).contains("앱으로 보는 답변");
    }

    @Test
    void theAppTakesNoQuestionWithoutASignInOrTheConsentTextOrOnAnotherBoard() throws Exception {
        var api = "/api/v1/boards/giq_desk/contact";
        var question = "{\"title\":\"앱 문의\",\"name\":\"누구\",\"contact\":\"010-1234-5678\",\"content\":\"묻습니다.\","
                + "\"agreeInquiry\":true}";
        assertThat(appCall("GET", api, null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", api, null, question).statusCode()).isEqualTo(401);

        var token = appToken("giq-member", BoardWebTest.PASSWORD);
        var other = board(openGroup("giq_other_group", "문의 아닌 그룹"), "giq_other", "문의 아닌 게시판", true);
        assertThat(appCall("GET", "/api/v1/boards/" + other.getCode() + "/contact", token, null).statusCode()).isEqualTo(404);

        consentText("");
        long before = count();
        assertThat(JsonPath.<Object>read(appCall("GET", api, token, null).body(), "$.consent")).isNull();
        assertThat(appCall("POST", api, token, question).statusCode()).isEqualTo(409);
        assertThat(count()).isEqualTo(before);
    }
}
