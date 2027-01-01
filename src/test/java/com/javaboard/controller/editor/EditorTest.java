package com.javaboard.controller.editor;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.EditorImageCleaner;
import com.javaboard.service.editor.EditorImageLimit;
import com.javaboard.service.editor.EditorImageMemberCleaner;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The web editor: boards switch between plain text and the editor; images (only PNG/JPEG/GIF/WebP by content, at most
 * the board's size) are uploaded first and tied to the post when it is saved; the page HTML is made by the server
 * from the checked document only, never from what the browser sent; administrators allow or forbid features on
 * /admin/editor. Usernames start with "ed-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EditorTest extends BoardWebTest {

    private static final String ADMIN = "ed-admin";
    private static final String PHONE_TOOLS = "/api/admin/editor/phone-tools";
    private static final String VIDEO = "dQw4w9WgXcQ";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private EditorImageCleaner cleaner;

    @Autowired
    private EditorImageMemberCleaner memberCleaner;

    @Autowired
    private EditorFeatures features;

    @Autowired
    private WordFilter wordFilter;

    private Board rich;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("ed-writer", "편집쓴이", "ed-other", "편집남이", "ed-leaver", "편집떠날이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("ed_group", "편집 그룹");
        rich = board(group, "ed_rich", new BoardEditor(ContentFormat.RICH));
        plain = board(group, "ed_plain", BoardEditor.TEXT);
    }

    @AfterEach
    void restoreSettings() {
        for (var setting : features.siteSettings()) {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                    setting.defaultValue(), setting.key());
            settingCache.onSaved(new SiteSettingChangedEvent(setting.key()));
        }
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                WordFilterList.CONTENT.defaultWords(), WordFilterList.CONTENT.settingKey());
        settingCache.onSaved(new SiteSettingChangedEvent(WordFilterList.CONTENT.settingKey()));
    }

    private Board board(com.javaboard.domain.board.BoardGroup group, String code, BoardEditor editor) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF, editor)));
    }

    private HttpResponse<String> upload(HttpClient client, Board board, Part part) throws Exception {
        var write = "/boards/" + board.getCode() + "/write";
        var action = "/boards/" + board.getCode() + "/images";
        return submitMultipart(client, write, action, Map.of(), List.of(part), request(action));
    }

    private long uploadPng(HttpClient client, int width, int height) throws Exception {
        return editorImage(client, rich, png(width, height));
    }

    private static String doc(String content) {
        return "{\"type\":\"doc\",\"content\":[" + content + "]}";
    }

    private static String paragraph(String text) {
        return "{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"" + text + "\"}]}";
    }

    private static String image(long id) {
        return "{\"type\":\"image\",\"attrs\":{\"id\":" + id + ",\"src\":\"https://evil.example/x.png\"}}";
    }

    private static Map<String, String> richFields(String title, String doc) {
        var fields = fields(title, "브라우저가 보낸 글자", false);
        fields.put("contentDoc", doc);
        return fields;
    }

    private HttpResponse<String> writeRich(HttpClient client, String title, String doc) throws Exception {
        var path = "/boards/" + rich.getCode() + "/write";
        return submitForm(client, path, path, richFields(title, doc));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private Long imageArticle(long imageId) {
        return jdbcTemplate.queryForObject("SELECT article_id FROM editor_images WHERE id = ?", Long.class, imageId);
    }

    private int images(long imageId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM editor_images WHERE id = ?", Integer.class, imageId);
    }

    private HttpResponse<byte[]> fetch(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void onlyImagesAreTaken() throws Exception {
        var writer = member("ed-writer");
        // A Word document, even named and typed as a picture, and a script are refused: the content decides.
        var doc = upload(writer, rich, new Part("file", "보고서.doc", "application/msword",
                "ÐÏ\u0011à word".getBytes(StandardCharsets.ISO_8859_1)));
        assertProblemAt(doc, 400, "/boards/ed_rich/images");
        assertThat(doc.body()).contains("이미지 파일(PNG, JPEG, GIF, WebP)만");
        assertThat(upload(writer, rich, new Part("file", "가짜.png", "image/png",
                "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8))).statusCode()).isEqualTo(400);
        // A board without the editor takes none; signed-out visitors cannot upload.
        assertThat(upload(writer, plain, new Part("file", "사진.png", "image/png", png(2, 2))).statusCode()).isEqualTo(404);
        var anonymous = browser();
        var action = "/boards/" + rich.getCode() + "/images";
        assertThat(submitMultipart(anonymous, "/login", action, Map.of(),
                List.of(new Part("file", "사진.png", "image/png", png(2, 2))), request(action)).statusCode())
                .isIn(302, 401, 403);
        // With the image feature forbidden, nothing is taken either.
        assertThat(sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"bold\"]}").statusCode())
                .isEqualTo(200);
        assertThat(upload(writer, rich, new Part("file", "사진.png", "image/png", png(2, 2))).statusCode()).isEqualTo(403);
    }

    @Test
    void aFileOverTheServersLimitIsRefusedInPlainWords() throws Exception {
        // Over the site setting editor.image_max_mb (20MB): refused before any page, without an error record
        // (other classes of this context may have left theirs, so only a new one counts).
        var errorsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM error_logs", Long.class);
        var big = upload(member("ed-writer"), rich, new Part("file", "큰.png", "image/png", new byte[21 * 1024 * 1024]));
        assertThat(big.statusCode()).isEqualTo(413);
        assertThat(big.body()).contains("파일이 너무 큽니다. 파일 1개는 20MB까지 올릴 수 있습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM error_logs", Long.class)).isEqualTo(errorsBefore);
    }

    @Test
    void theUploadCeilingsAreSiteSettingsThatApplyWhenSaved() throws Exception {
        try {
            uploadCeilings("2", "1");
            var errorsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM error_logs", Long.class);
            var overRequest = upload(member("ed-writer"), rich,
                    new Part("file", "큰.png", "image/png", new byte[1024 * 1024 + 1]));
            assertThat(overRequest.statusCode()).isEqualTo(413);
            assertThat(overRequest.body()).contains("한 번에 올리는 파일이 너무 큽니다. 모두 합쳐 1MB까지 올릴 수 있습니다.");

            uploadCeilings("1", "100");
            var overFile = upload(member("ed-writer"), rich,
                    new Part("file", "큰.png", "image/png", new byte[1024 * 1024 + 1]));
            assertThat(overFile.statusCode()).isEqualTo(413);
            assertThat(overFile.body()).contains("파일이 너무 큽니다. 파일 1개는 1MB까지 올릴 수 있습니다.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM error_logs", Long.class)).isEqualTo(errorsBefore);
            assertThat(upload(member("ed-writer"), rich, new Part("file", "사진.png", "image/png", png(2, 2))).statusCode())
                    .isEqualTo(200);
        } finally {
            uploadCeilings("20", "100");
        }
    }

    private void uploadCeilings(String fileMb, String requestMb) {
        for (var setting : Map.of(EditorImageLimit.KEY, fileMb, AttachmentLimits.REQUEST_KEY, requestMb).entrySet()) {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", setting.getValue(),
                    setting.getKey());
            settingCache.onSaved(new SiteSettingChangedEvent(setting.getKey()));
        }
    }

    @Test
    void thePageShowsOnlyServerMadeHtmlWithThePostsOwnImagesAndNocookieVideos() throws Exception {
        var writer = member("ed-writer");
        long mine = uploadPng(writer, 4, 2);
        long others = uploadPng(member("ed-other"), 2, 2);
        // The uploader alone sees an image that is not in a post yet.
        assertThat(fetch(writer, "/boards/ed_rich/images/" + mine).statusCode()).isEqualTo(200);
        assertThat(fetch(member("ed-other"), "/boards/ed_rich/images/" + mine).statusCode()).isEqualTo(404);
        assertThat(fetch(browser(), "/boards/ed_rich/images/" + mine).statusCode()).isEqualTo(404);

        var saved = writeRich(writer, "편집기 글", doc(paragraph("안녕 <script>alert(1)</script>") + "," + image(mine) + ","
                + image(others) + ",{\"type\":\"youtube\",\"attrs\":{\"videoId\":\"" + VIDEO + "\"}},"
                + "{\"type\":\"rawHtml\",\"attrs\":{\"html\":\"<img src=x onerror=alert(1)>\"}}"));
        long article = postId(saved);
        assertThat(imageArticle(mine)).isEqualTo(article);
        assertThat(imageArticle(others)).as("someone else's image is never taken into the post").isNull();
        var row = jdbcTemplate.queryForMap("SELECT content, content_format FROM articles WHERE id = ?", article);
        assertThat(row).containsEntry("CONTENT_FORMAT", "RICH")
                .containsEntry("CONTENT", "안녕 <script>alert(1)</script>\n[이미지]\n[이미지]\n[동영상]");

        var html = page(browser(), post(rich, article));
        assertThat(html).contains("안녕 &lt;script&gt;alert(1)&lt;/script&gt;")
                .contains("src=\"/boards/ed_rich/images/" + mine + "\"")
                .contains("src=\"https://www.youtube-nocookie.com/embed/" + VIDEO + "\"")
                .doesNotContain("evil.example", "images/" + others + "\"", "onerror", "<script>alert");
        var response = get(browser(), post(rich, article));
        assertThat(response.headers().firstValue("Content-Security-Policy").orElseThrow())
                .contains("frame-src 'self' https://www.youtube-nocookie.com").contains("script-src 'self'");

        // Now in a post, readers get it, sent by the application as an image that is never sniffed.
        var picture = fetch(browser(), "/boards/ed_rich/images/" + mine);
        assertThat(picture.statusCode()).isEqualTo(200);
        assertThat(picture.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValue(MediaType.IMAGE_PNG_VALUE);
        assertThat(picture.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(picture.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("sandbox");
        // The same image id under another board is not found.
        assertThat(fetch(browser(), "/boards/ed_plain/images/" + mine).statusCode()).isEqualTo(404);

        // Forbidding videos hides them in stored posts too, and allowing them again shows them.
        var saveFeatures = sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"bold\",\"image\"]}");
        assertThat(saveFeatures.statusCode()).as(saveFeatures.body()).isEqualTo(200);
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("TARGET_ID", EditorFeatures.KEY);
        assertThat(page(browser(), post(rich, article))).doesNotContain("youtube-nocookie.com/embed")
                .contains("images/" + mine);
    }

    @Test
    void editingDropsImagesNoLongerShownAndDeletingThePostDeletesTheRest() throws Exception {
        var writer = member("ed-writer");
        long kept = uploadPng(writer, 2, 2);
        long dropped = uploadPng(writer, 2, 2);
        long article = postId(writeRich(writer, "두 이미지", doc(image(kept) + "," + image(dropped))));
        assertThat(imageArticle(dropped)).isEqualTo(article);

        var edit = post(rich, article) + "/edit";
        assertThat(location(submitForm(writer, edit, edit, richFields("한 이미지", doc(image(kept))))))
                .endsWith(post(rich, article));
        assertThat(images(dropped)).isZero();
        assertThat(imageArticle(kept)).isEqualTo(article);

        assertThat(location(submitForm(writer, post(rich, article), post(rich, article) + "/delete", Map.of())))
                .contains("/boards/ed_rich?deleted");
        assertThat(images(kept)).isZero();
    }

    @Test
    void myPicturesPastedFromAnotherPostOfMineAreCopiedAndOthersAreNot() throws Exception {
        var writer = member("ed-writer");
        long mine = uploadPng(writer, 2, 2);
        long old = postId(writeRich(writer, "지난 글", doc(image(mine))));
        long copy = postId(writeRich(writer, "복사해 쓴 글", doc(paragraph("새 글") + "," + image(mine))));
        long shown = jdbcTemplate.queryForObject("SELECT id FROM editor_images WHERE article_id = ?", Long.class, copy);
        assertThat(shown).isNotEqualTo(mine);
        assertThat(page(writer, post(rich, copy))).contains("images/" + shown).doesNotContain("images/" + mine + "\"");
        assertThat(imageArticle(mine)).isEqualTo(old);

        long taken = postId(writeRich(member("ed-other"), "남의 사진 글", doc(paragraph("글") + "," + image(mine))));
        assertThat(jdbcTemplate.queryForList("SELECT id FROM editor_images WHERE article_id = ?", taken)).isEmpty();

        submitForm(writer, post(rich, old), post(rich, old) + "/delete", Map.of());
        assertThat(images(shown)).isEqualTo(1);
    }

    @Test
    void theTextMadeFromTheDocumentFollowsThePostRules() throws Exception {
        var writer = member("ed-writer");
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", "금지단어",
                WordFilterList.CONTENT.settingKey());
        settingCache.onSaved(new SiteSettingChangedEvent(WordFilterList.CONTENT.settingKey()));
        var refused = writeRich(writer, "금지 글", doc(paragraph("여기 금지 단어")));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("금지단어", "content-error");

        var tooLong = writeRich(writer, "긴 글", doc(paragraph("가".repeat(20_001))));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("content-error");
        var broken = writeRich(writer, "깨진 글", "{\"type\":\"doc\"");
        assertThat(broken.body()).contains("본문을 읽을 수 없습니다");
    }

    @Test
    void boardsSwitchBetweenTextAndTheEditor() throws Exception {
        var writer = member("ed-writer");
        assertThat(page(writer, "/boards/ed_rich/write")).contains("data-rich-editor", "/site-ui/editor")
                .contains("data-upload-url=\"/boards/ed_rich/images\"");
        assertThat(page(writer, "/boards/ed_plain/write")).doesNotContain("data-rich-editor", "site-ui/editor");

        // Without scripts the text box still works: the text becomes paragraphs.
        var path = "/boards/ed_rich/write";
        long typed = postId(submitForm(writer, path, path, fields("스크립트 없이", "첫 줄\n<b>둘째</b>", false)));
        assertThat(page(browser(), post(rich, typed))).contains("<p>첫 줄</p><p>&lt;b&gt;둘째&lt;/b&gt;</p>");

        // A text board ignores a document; an editor post edited after the board turned to text becomes text.
        var plainPath = "/boards/ed_plain/write";
        long text = postId(submitForm(writer, plainPath, plainPath, richFields("텍스트 글", doc(paragraph("무시")))));
        assertThat(jdbcTemplate.queryForMap("SELECT content, content_format FROM articles WHERE id = ?", text))
                .containsEntry("CONTENT", "브라우저가 보낸 글자").containsEntry("CONTENT_FORMAT", "TEXT");

        long image = uploadPng(writer, 2, 2);
        long article = postId(writeRich(writer, "바뀔 글", doc(paragraph("굵은 글") + "," + image(image))));
        jdbcTemplate.update("UPDATE boards SET content_editor = 'TEXT' WHERE id = ?", rich.getId());
        try {
            var edit = post(rich, article) + "/edit";
            assertThat(page(writer, edit)).contains("editor-loses-format").doesNotContain("data-rich-editor");
            assertThat(page(browser(), post(rich, article))).contains("<p>굵은 글</p>");
            submitForm(writer, edit, edit, fields("바뀐 글", "굵은 글", false));
            assertThat(jdbcTemplate.queryForObject("SELECT content_format FROM articles WHERE id = ?", String.class, article))
                    .isEqualTo("TEXT");
            assertThat(images(image)).isZero();
        } finally {
            jdbcTemplate.update("UPDATE boards SET content_editor = 'RICH' WHERE id = ?", rich.getId());
        }
    }

    @Test
    void looseImagesGoAfterADayAndWithTheirUploader() throws Exception {
        long old = uploadPng(member("ed-writer"), 2, 2);
        long fresh = uploadPng(member("ed-writer"), 2, 2);
        jdbcTemplate.update("UPDATE editor_images SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(2, ChronoUnit.DAYS)), old);
        cleaner.removeLoose();
        assertThat(images(old)).isZero();
        assertThat(images(fresh)).isOne();

        var leaver = member("ed-leaver");
        long loose = uploadPng(leaver, 2, 2);
        long shown = uploadPng(leaver, 2, 2);
        long article = postId(writeRich(leaver, "떠날 글", doc(image(shown))));
        transactionTemplate.executeWithoutResult(status -> memberCleaner.clean(Long.valueOf(userId("ed-leaver"))));
        // Images stay in the post without the member; a loose one is nobody's and goes with the daily clean-up.
        assertThat(imageArticle(shown)).isEqualTo(article);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM editor_images WHERE uploader_id IS NULL AND id IN (?, ?)",
                Integer.class, loose, shown)).isEqualTo(2);
        assertThat(fetch(leaver, "/boards/ed_rich/images/" + loose).statusCode()).isEqualTo(404);
        jdbcTemplate.update("UPDATE editor_images SET created_at = ? WHERE id IN (?, ?)",
                Timestamp.from(Instant.now().minus(2, ChronoUnit.DAYS)), loose, shown);
        cleaner.removeLoose();
        assertThat(images(loose)).isZero();
        assertThat(images(shown)).isOne();
    }

    @Test
    void administratorsSeeWhatIsAllowedAndWhatIsAlwaysForbidden() throws Exception {
        var html = send(request("/admin/editor", ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(html.statusCode()).isEqualTo(200);
        assertThat(html.body()).contains("허용할 기능", "유튜브 동영상", "언제나 금지", "javascript:", "doc")
                .contains("value=\"youtube\"", "틱톡 동영상", "value=\"tiktok\"");

        var unknown = sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"bold\",\"script\"]}");
        assertProblemAt(unknown, 400, "/api/admin/editor");
        var none = sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[]}");
        assertThat(none.statusCode()).as(none.body()).isEqualTo(200);
        assertThat(JsonPath.<List<Boolean>>read(none.body(), "$.features[*].allowed")).containsOnly(false);
        assertThat(features.allowed()).isEmpty();
        assertThat(page(member("ed-writer"), "/boards/ed_rich/write")).doesNotContain("data-features=");
    }

    /** One size for every board, changed beside the features and apart from the limit of attached files. */
    @Test
    void administratorsChooseHowLargeAPictureMayBe() throws Exception {
        try {
            var saved = imageSize("1");
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
            assertThat(JsonPath.<Integer>read(saved.body(), "$.imageMaxMb")).isEqualTo(1);
            assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("TARGET_ID", EditorImageLimit.KEY);
            var html = send(request("/admin/editor", ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
            assertThat(html.body()).containsPattern("name=\"imageMaxMb\"[^>]*value=\"1\"");

            var over = new byte[1024 * 1024 + 1];
            var refused = upload(member("ed-writer"), rich, new Part("file", "큰.png", "image/png", over));
            assertThat(refused.statusCode()).isEqualTo(413);
            assertThat(refused.body()).contains("1MB까지 올릴 수 있습니다.");

            // A size that is not sent stays, and one no request can carry is refused.
            assertThat(sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"image\"]}").statusCode()).isEqualTo(200);
            for (var wrong : List.of("0", "101")) {
                var answer = imageSize(wrong);
                assertThat(answer.statusCode()).as(wrong).isEqualTo(400);
                assertThat(answer.body()).contains("1~100 사이의 정수");
            }
            assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                    EditorImageLimit.KEY)).isEqualTo("1");

            // Over the limit of one attached file, which is another setting.
            assertThat(imageSize("30").statusCode()).isEqualTo(200);
            var large = java.util.Arrays.copyOf(png(2, 2), 21 * 1024 * 1024);
            assertThat(upload(member("ed-writer"), rich, new Part("file", "큰.png", "image/png", large)).statusCode()).isEqualTo(200);
        } finally {
            uploadCeilings("20", "100");
        }
    }

    private HttpResponse<String> imageSize(String megabytes) throws Exception {
        return sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"image\"],\"imageMaxMb\":" + megabytes + "}");
    }

    @Test
    void administratorsChooseWhatAPhoneShowsFirst() throws Exception {
        var chosen = sendJson("PUT", PHONE_TOOLS, ADMIN, PASSWORD, "{\"tools\":[\"link\",\"youtube\",\"bold\",\"link\"]}");
        assertThat(chosen.statusCode()).as(chosen.body()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(chosen.body(), "$.phoneTools")).containsExactly("link", "youtube", "bold");
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("TARGET_ID", EditorFeatures.PHONE_KEY);
        assertThat(page(member("ed-writer"), "/boards/ed_rich/write")).contains("data-phone-tools=\"link,youtube,bold\"");

        // A tool that is not allowed is not shown there either, and comes back to its place with the permission.
        sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"bold\",\"link\"]}");
        assertThat(features.phoneTools()).containsExactly("link", "bold");
        sendJson("PUT", "/api/admin/editor", ADMIN, PASSWORD, "{\"allowed\":[\"bold\",\"link\",\"youtube\"]}");
        assertThat(features.phoneTools()).containsExactly("link", "youtube", "bold");

        assertProblemAt(sendJson("PUT", PHONE_TOOLS, ADMIN, PASSWORD, "{\"tools\":[\"bold\",\"script\"]}"), 400, PHONE_TOOLS);
        assertProblemAt(sendJson("PUT", PHONE_TOOLS, ADMIN, PASSWORD, "{\"tools\":[null]}"), 400, PHONE_TOOLS);
        assertProblemAt(sendJson("PUT", PHONE_TOOLS, ADMIN, PASSWORD, "{}"), 400, PHONE_TOOLS);
        assertThat(features.phoneTools()).containsExactly("link", "youtube", "bold");
        assertThat(sendJson("PUT", PHONE_TOOLS, ADMIN, PASSWORD, "{\"tools\":[]}").statusCode()).isEqualTo(200);
        assertThat(features.phoneTools()).isEmpty();
    }
}
