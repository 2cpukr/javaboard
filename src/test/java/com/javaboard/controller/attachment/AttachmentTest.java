package com.javaboard.controller.attachment;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.ThumbnailSlots;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Post attachments: each board's rules (on/off, count, size, extensions, images only), images above or below the text
 * (a smaller copy of wide ones), downloads and original images sent only by the application after the permission
 * check and recorded, files gone with the post while the history stays. Usernames start with "att-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AttachmentTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private AttachmentStore store;

    @Autowired
    private ThumbnailSlots slots;

    /** The store's folder (the configured one has a random part that differs on each lookup). */
    private Path uploadDir;

    private Board files;
    private Board images;
    private Board plain;
    private Board locked;

    @BeforeAll
    void seed() {
        uploadDir = (Path) ReflectionTestUtils.getField(store, "directory");
        members(Map.of("att-writer", "첨부쓴이", "att-reader", "첨부읽은이", "att-leaver", "첨부떠날이", "att-taker", "첨부받는이",
                "att-other", "첨부다른이", "att-resumer", "첨부이어받는이", "att-resumer2", "첨부나눠받는이", "att-robot", "첨부로봇"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("att-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("att_group", "첨부 그룹");
        allow("BOARD_GROUP", group.getId(), AclPermission.DOWNLOAD, AclSubjectType.LEVEL, "2");
        files = board(group, "att_files", new BoardAttachments(true, 3, 100, "txt, png", false, ImagePosition.BOTTOM, 200, true));
        images = board(group, "att_images", new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false));
        plain = board(group, "att_plain", BoardAttachments.OFF);
        locked = board(group, "att_locked", new BoardAttachments(true, 2, 100, "", false, ImagePosition.TOP, 800, false));
        // Members read the locked board but may not download from it (its own rules, so the group's do not apply).
        allow("BOARD", locked.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", locked.getId(), AclPermission.READ, AclSubjectType.LEVEL, "1");
        allow("BOARD", locked.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
    }

    private Board board(com.javaboard.domain.board.BoardGroup group, String code, BoardAttachments rules) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, false, false, rules)));
    }

    private static Part text(String name, String content) {
        return new Part("files", name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> writeWith(HttpClient client, Board board, String title, List<Part> parts) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        return submitMultipart(client, path, path, fields(title, "첨부 내용", false), parts);
    }

    private long postWith(Board board, String title, List<Part> parts) throws Exception {
        return postId(writeWith(member("att-writer"), board, title, parts));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private List<Long> fileIds(long article) {
        return jdbcTemplate.queryForList("SELECT id FROM article_attachments WHERE article_id = ? ORDER BY position",
                Long.class, article);
    }

    private HttpResponse<byte[]> fetch(HttpClient client, String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private int downloads(long fileId, String type) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attachment_downloads WHERE attachment_id = ? AND access_type = ?",
                Integer.class, fileId, type);
    }

    @Test
    void filesAreListedImagesShownSmallerAndSentOnlyThroughTheApplication() throws Exception {
        long article = postWith(files, "파일 글", List.of(text("메모.txt", "hello"),
                new Part("files", "넓은.png", "image/png", png(400, 100))));
        var ids = fileIds(article);
        assertThat(ids).hasSize(2);

        var reader = member("att-reader");
        var html = page(reader, post(files, article));
        assertThat(html).contains("메모.txt", "넓은.png", "첨부 파일", "원본 보기")
                .contains(post(files, article) + "/files/" + ids.get(1) + "/image")
                .contains("width=\"200\"", "height=\"50\"")
                .satisfies(inOrder("article-content", "attachment-images"))
                .as("below the text, pictures load as they come into view").contains("loading=\"lazy\"")
                .doesNotContain("fetchpriority");

        // The list under the post is for the other files: a picture is only looked at, there and by its address.
        var list = html.substring(html.indexOf("id=\"files-title\""));
        assertThat(list.substring(0, list.indexOf("</section>"))).contains("메모.txt", ">1</span>")
                .doesNotContain("넓은.png", "원본 보기");
        assertThat(html).doesNotContain("href=\"" + post(files, article) + "/files/" + ids.get(1) + "\"");
        assertThat(fetch(reader, post(files, article) + "/files/" + ids.get(1)).statusCode()).isEqualTo(404);

        // The writer's edit form lists both with the count, a small picture for the image and a box to delete each.
        var form = page(member("att-writer"), post(files, article) + "/edit");
        assertThat(form).satisfies(inOrder("attachment-add", ">2/3<", "attachment-existing attachment-paper", ">메모.txt<", ">5B<",
                "name=\"removeFiles\"", "attachment-existing attachment-photo",
                "src=\"" + post(files, article) + "/files/" + ids.get(1) + "/image?size=small\"", ">넓은.png<", "name=\"removeFiles\""));

        // The picture in the post is the smaller copy.
        var image = fetch(reader, post(files, article) + "/files/" + ids.get(1) + "/image");
        assertThat(image.statusCode()).isEqualTo(200);
        assertThat(ImageIO.read(new ByteArrayInputStream(image.body())).getWidth()).isEqualTo(200);
        assertThat(image.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(image.headers().firstValue(HttpHeaders.CACHE_CONTROL)).as("kept by the browser, never by a CDN")
                .hasValue("private, max-age=2592000");
        assertThat(downloads(ids.get(1), "ORIGINAL") + downloads(ids.get(1), "DOWNLOAD")).isZero();

        // The download: attachment, never run by the browser, recorded with who and where.
        var download = fetch(reader, post(files, article) + "/files/" + ids.get(0));
        assertThat(download.statusCode()).isEqualTo(200);
        assertThat(new String(download.body(), StandardCharsets.UTF_8)).isEqualTo("hello");
        assertThat(download.headers().firstValue(HttpHeaders.CONTENT_DISPOSITION).orElseThrow()).startsWith("attachment");
        assertThat(download.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("sandbox");
        assertThat(download.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElseThrow()).contains("no-store");
        assertThat(download.headers().firstValue("X-Robots-Tag")).as("the post is searched, not its files").hasValue("noindex");
        assertThat(image.headers().firstValue("X-Robots-Tag")).as("pictures in a public post may be searched").isEmpty();
        var row = jdbcTemplate.queryForMap("SELECT * FROM attachment_downloads WHERE attachment_id = ?", ids.get(0));
        assertThat(row).containsEntry("ACCESS_TYPE", "DOWNLOAD").containsEntry("FILE_NAME", "메모.txt")
                .containsEntry("USER_ID", Long.valueOf(userId("att-reader"))).containsEntry("USER_AGENT", USER_AGENT)
                .containsEntry("BOARD_ID", files.getId());
        assertThat(row.get("IP_ADDRESS").toString()).isNotBlank();
        assertThat(jdbcTemplate.queryForObject("SELECT download_count FROM article_attachments WHERE id = ?", Long.class,
                ids.get(0))).isEqualTo(1L);
        assertThat(page(reader, post(files, article))).contains("다운로드 1회");

        // The original image, offered by this board, is recorded as well.
        var original = fetch(reader, post(files, article) + "/files/" + ids.get(1) + "/original");
        assertThat(original.statusCode()).isEqualTo(200);
        assertThat(ImageIO.read(new ByteArrayInputStream(original.body())).getWidth()).isEqualTo(400);
        assertThat(downloads(ids.get(1), "ORIGINAL")).isEqualTo(1);
        assertThat(original.headers().firstValue("X-Robots-Tag")).hasValue("noindex");
        assertThat(html).as("search engines are not sent to the files").contains("download rel=\"nofollow\"")
                .contains("rel=\"nofollow noopener\"");

        // Visitors see the files but must sign in to take them; the stored names are not web addresses.
        var visitor = browser();
        assertThat(page(visitor, post(files, article))).contains("메모.txt", "로그인");
        assertThat(fetch(visitor, post(files, article) + "/files/" + ids.get(0)).statusCode()).isEqualTo(403);
        assertThat(fetch(visitor, post(files, article) + "/files/" + ids.get(1) + "/image").statusCode()).isEqualTo(200);
        var stored = jdbcTemplate.queryForObject("SELECT stored_name FROM article_attachments WHERE id = ?", String.class, ids.get(0));
        assertThat(get(visitor, "/" + stored).statusCode()).isNotEqualTo(200);
        assertThat(get(visitor, "/attachments/" + stored).statusCode()).isNotEqualTo(200);
        // A file of another post is not found through this one.
        long other = postWith(files, "다른 글", List.of(text("다른.txt", "x")));
        assertThat(fetch(reader, post(files, other) + "/files/" + ids.get(0)).statusCode()).isEqualTo(404);
    }

    /** One copy at a time, and its slot taken until closed. */
    private class BusySlot implements AutoCloseable {

        private final CountDownLatch finish = new CountDownLatch(1);
        private final Thread worker;

        BusySlot() throws InterruptedException {
            assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = '1' WHERE setting_key = ?",
                    ThumbnailSlots.KEY)).isEqualTo(1);
            var started = new CountDownLatch(1);
            worker = new Thread(() -> slots.run(() -> {
                started.countDown();
                try {
                    finish.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "busy";
            }));
            worker.start();
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        }

        @Override
        public void close() throws InterruptedException {
            finish.countDown();
            worker.join(5000);
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = ?", ThumbnailSlots.KEY);
        }
    }

    @Test
    void aPictureUploadedWhileTheServerIsBusyGetsItsSmallerCopyLater() throws Exception {
        long article;
        try (var busy = new BusySlot()) {
            article = postWith(files, "바쁠 때 올린 사진", List.of(new Part("files", "바쁜.png", "image/png", png(400, 100))));
            long fileId = fileIds(article).get(0);
            var asUploaded = fetch(member("att-reader"), post(files, article) + "/files/" + fileId + "/image");
            assertThat(ImageIO.read(new ByteArrayInputStream(asUploaded.body())).getWidth())
                    .as("no slot freed in time: shown as uploaded").isEqualTo(400);
            assertThat(jdbcTemplate.queryForObject("SELECT thumbnail_name FROM article_attachments WHERE id = ?",
                    String.class, fileId)).isNull();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM thumbnail_jobs WHERE kind = 'ATTACHMENT' "
                    + "AND file_id = ?", Integer.class, fileId)).isEqualTo(1);

            // Still busy: the queue leaves the job for later.
            thumbnailQueue.work();
            assertThat(jdbcTemplate.queryForObject("SELECT attempts FROM thumbnail_jobs WHERE file_id = ?",
                    Integer.class, fileId)).isZero();
        }
        long fileId = fileIds(article).get(0);
        makeTheCopiesLeft();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM thumbnail_jobs WHERE file_id = ?", Integer.class,
                fileId)).isZero();
        var thumbnail = jdbcTemplate.queryForObject("SELECT thumbnail_name FROM article_attachments WHERE id = ?",
                String.class, fileId);
        assertThat(thumbnail).endsWith("-t");
        assertThat(uploadDir.resolve(thumbnail.substring(0, 2)).resolve(thumbnail)).exists();
        var image = fetch(member("att-reader"), post(files, article) + "/files/" + fileId + "/image");
        assertThat(ImageIO.read(new ByteArrayInputStream(image.body())).getWidth()).isEqualTo(200);
    }

    @Test
    void severalPicturesAreSavedFirstAndEachIsSentOnceItsCopyIsMade() throws Exception {
        long article = postWith(files, "사진 여러 장", List.of(new Part("files", "하나.png", "image/png", png(400, 100)),
                new Part("files", "둘.png", "image/png", png(600, 300)), new Part("files", "작은.png", "image/png", png(100, 50))));
        var ids = fileIds(article);
        var reader = member("att-reader");
        var widths = new java.util.ArrayList<Integer>();
        for (var id : ids) {
            var image = fetch(reader, post(files, article) + "/files/" + id + "/image");
            widths.add(ImageIO.read(new ByteArrayInputStream(image.body())).getWidth());
        }
        assertThat(widths).as("the board's width, a narrower one as it is").containsExactly(200, 200, 100);
        assertThat(jdbcTemplate.queryForList("SELECT thumbnail_name FROM article_attachments WHERE article_id = ? "
                + "ORDER BY position", String.class, article)).satisfiesExactly(
                name -> assertThat(name).endsWith("-t"), name -> assertThat(name).endsWith("-t"), name -> assertThat(name).isNull());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM thumbnail_jobs WHERE file_id IN (?, ?, ?)",
                Integer.class, ids.get(0), ids.get(1), ids.get(2))).isZero();
    }

    @Test
    void aPostDeletedBeforeItsCopiesAreMadeLeavesNoFiles() throws Exception {
        long article;
        String stored;
        try (var busy = new BusySlot()) {
            article = postWith(files, "바로 지운 글", List.of(new Part("files", "지운.png", "image/png", png(600, 300))));
            stored = jdbcTemplate.queryForObject("SELECT stored_name FROM article_attachments WHERE article_id = ?",
                    String.class, article);
            assertThat(uploadDir.resolve(stored.substring(0, 2)).resolve(stored)).exists();
            submitForm(member("att-writer"), post(files, article), post(files, article) + "/delete", Map.of());
            assertThat(fileIds(article)).isEmpty();
        }
        makeTheCopiesLeft();
        for (var suffix : List.of("", "-t", "-s")) {
            assertThat(uploadDir.resolve(stored.substring(0, 2)).resolve(stored + suffix)).doesNotExist();
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM thumbnail_jobs", Integer.class)).isZero();
    }

    /** A 1000x100 WebP picture (Java's own image readers cannot read WebP). */
    private static final byte[] WIDE_WEBP = java.util.Base64.getDecoder().decode(
            "UklGRlABAABXRUJQVlA4IEQBAAAwHACdASroA2QAPtFosVMoJiSioCgBABoJaW7hd2EMhDiAAAJ7APfbJyHvtk5D32ych77ZOQ99snIe+2TkPfbJyI+E0Y3N+worY99D94DfX/S2/GyLrtqcIL61poX2E0Y3JyHvtk5D32ych77ZOQ99snIe+2TkPfbJyHvtk5D32ych77ZOQ99snIe+2TkPfbJyHvtk5D32ych77ZOQ99snIe+2TkPfbJyHvtk5D32ych77ZOQ99snIe+2TkPfbJyHvtk5D32ych77ZOQ99wAQPfbJyHvtk5D32ych77ZOQ99snIe+2TkPfWAAA/v9oc//an0Z8TwH//G/ibzKJSGIxjcQAwboxuIAYN0Y3EAMG6MbiAGDdGNxADBujG4gBg3RjcQAwboxuJkXcIAABRAgAAYJQAAKN0CAACmBAAAAAAAAAAAA=");

    @Test
    void aWideWebpPictureIsShownAsASmallerCopy() throws Exception {
        long article = postWith(images, "WebP 사진", List.of(new Part("files", "넓은.webp", "image/webp", WIDE_WEBP)));
        long fileId = fileIds(article).get(0);
        var image = fetch(member("att-writer"), post(images, article) + "/files/" + fileId + "/image");
        assertThat(image.statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT thumbnail_name FROM article_attachments WHERE id = ?",
                String.class, fileId)).endsWith("-t");
        assertThat(ImageIO.read(new ByteArrayInputStream(image.body())).getWidth()).isEqualTo(800);
    }

    @Test
    void aLargePictureGetsAWebpCopyAndASmallOneForSmallScreens() throws Exception {
        long article = postWith(images, "큰 사진", List.of(new Part("files", "큰.png", "image/png", png(1000, 500))));
        long fileId = fileIds(article).get(0);
        var reader = member("att-writer");
        var base = post(images, article) + "/files/" + fileId + "/image";
        var shown = fetch(reader, base);
        assertThat(shown.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValue("image/webp");
        assertThat(ImageIO.read(new ByteArrayInputStream(shown.body())).getWidth()).isEqualTo(800);
        var small = fetch(reader, base + "?size=small");
        assertThat(small.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValue("image/webp");
        assertThat(ImageIO.read(new ByteArrayInputStream(small.body())).getWidth()).isEqualTo(400);
        assertThat(small.body().length).isLessThan(shown.body().length);
        assertThat(page(reader, post(images, article))).contains("srcset=\"" + base + "?size=small 400w, " + base + " 800w\"")
                .as("the first picture above the text is fetched at once").contains("fetchpriority=\"high\"")
                .doesNotContain("loading=\"lazy\"");

        // Both copies sit beside the file.
        var stored = jdbcTemplate.queryForObject("SELECT stored_name FROM article_attachments WHERE id = ?", String.class, fileId);
        var folder = uploadDir.resolve(stored.substring(0, 2));
        assertThat(folder.resolve(stored + "-s")).exists();
        assertThat(folder.resolve(stored + "-t")).exists();
    }

    /** A search engine's download is recorded and limited (its User-Agent is easy to fake) but not counted on the post. */
    @Test
    void aSearchEnginesDownloadIsRecordedButNotCounted() throws Exception {
        long article = postWith(files, "로봇 받기", List.of(text("로봇.txt", "bot")));
        long file = fileIds(article).get(0);
        var robot = member("att-robot");
        var response = robot.send(request(post(files, article) + "/files/" + file)
                .setHeader("User-Agent", "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)")
                .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(downloads(file, "DOWNLOAD")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT download_count FROM article_attachments WHERE id = ?", Integer.class,
                file)).isZero();
    }

    @Test
    void resumingOrTakingAFileInPartsIsOneDownload() throws Exception {
        long article = postWith(files, "이어받기", List.of(text("긴.txt", "0123456789")));
        long file = fileIds(article).get(0);
        String address = post(files, article) + "/files/" + file;
        var member = member("att-resumer");
        // Asking for the size first counts nothing.
        var head = member.send(request(address).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(head.statusCode()).isEqualTo(200);
        assertThat(downloads(file, "DOWNLOAD")).isZero();
        // The rest of a file never taken is a download (skipping the first byte does not avoid the history).
        var rest = ranged(member, address, "bytes=1-");
        assertThat(rest.statusCode()).isEqualTo(206);
        assertThat(new String(rest.body(), StandardCharsets.UTF_8)).isEqualTo("123456789");
        assertThat(downloads(file, "DOWNLOAD")).isEqualTo(1);
        // Later parts of it are the same download, the file from its start again is a new one.
        assertThat(ranged(member, address, "bytes=5-").statusCode()).isEqualTo(206);
        assertThat(ranged(member, address, "bytes=-3").statusCode()).isEqualTo(206);
        assertThat(downloads(file, "DOWNLOAD")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT download_count FROM article_attachments WHERE id = ?", Integer.class, file))
                .isEqualTo(1);
        assertThat(ranged(member, address, "bytes=0-4").statusCode()).isEqualTo(206);
        assertThat(downloads(file, "DOWNLOAD")).isEqualTo(2);
        // Another member's part is their own download.
        assertThat(ranged(member("att-resumer2"), address, "bytes=5-").statusCode()).isEqualTo(206);
        assertThat(downloads(file, "DOWNLOAD")).isEqualTo(3);
    }

    private HttpResponse<byte[]> ranged(HttpClient client, String path, String range) throws Exception {
        return client.send(request(path).header(HttpHeaders.RANGE, range).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void theDailyDownloadLimitsStopAMemberAndAreOffByDefault() throws Exception {
        long article = postWith(files, "받기 한도", List.of(text("하나.txt", "1"), text("둘.txt", "22")));
        var ids = fileIds(article);
        var member = member("att-taker");
        // No limit by default.
        assertThat(fetch(member, post(files, article) + "/files/" + ids.get(0)).statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = '2' WHERE setting_key = ?",
                com.javaboard.service.attachment.DownloadQuota.COUNT_KEY)).isEqualTo(1);
        try {
            assertThat(fetch(member, post(files, article) + "/files/" + ids.get(1)).statusCode()).isEqualTo(200);
            var refused = fetch(member, post(files, article) + "/files/" + ids.get(0));
            assertThat(refused.statusCode()).isEqualTo(429);
            assertThat(new String(refused.body(), StandardCharsets.UTF_8)).contains("오늘 받을 수 있는 파일 수(2개)");
            assertThat(downloads(ids.get(0), "DOWNLOAD")).as("a refused download is not recorded").isEqualTo(1);
            // Another member has their own count.
            assertThat(fetch(member("att-other"), post(files, article) + "/files/" + ids.get(0)).statusCode()).isEqualTo(200);
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = ?",
                    com.javaboard.service.attachment.DownloadQuota.COUNT_KEY);
        }
    }

    @Test
    void eachBoardsRulesRefuseFilesAndKeepTheForm() throws Exception {
        var before = storedNames();
        var writer = member("att-writer");
        var tooMany = writeWith(writer, files, "너무 많음", List.of(text("a.txt", "a"), text("b.txt", "b"),
                text("c.txt", "c"), text("d.txt", "d")));
        assertThat(tooMany.statusCode()).isEqualTo(200);
        assertThat(tooMany.body()).contains("파일은 3개까지 첨부할 수 있습니다.", "너무 많음");

        var tooBig = writeWith(writer, files, "너무 큼", List.of(text("big.txt", "x".repeat(101 * 1024))));
        assertThat(tooBig.body()).contains("big.txt: 파일은 100KB까지 첨부할 수 있습니다.");

        assertThat(writeWith(writer, files, "형식", List.of(text("run.exe", "MZ"))).body())
                .contains("run.exe: 첨부할 수 있는 파일 형식은 txt, png입니다.");

        // Images only: decided by the content, not the name.
        assertThat(writeWith(writer, images, "가짜 이미지", List.of(new Part("files", "fake.png", "image/png",
                "<script>".getBytes(StandardCharsets.UTF_8)))).body())
                .contains("fake.png: 이미지 파일(PNG, JPEG, GIF, WebP)만 첨부할 수 있습니다.");

        assertThat(writeWith(writer, plain, "꺼진 게시판", List.of(text("a.txt", "a"))).body())
                .contains("이 게시판에는 파일을 첨부할 수 없습니다.");
        assertThat(page(writer, "/boards/" + plain.getCode() + "/write")).doesNotContain("type=\"file\"");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title IN ('너무 많음', '너무 큼', '형식', "
                + "'가짜 이미지', '꺼진 게시판')", Integer.class)).isZero();
        assertThat(storedNames()).as("no refused file is kept").isEqualTo(before);

        // A small image on an images-only board: shown above the text at its own size, no original view.
        long article = postWith(images, "작은 이미지", List.of(new Part("files", "small.png", "image/png", png(120, 60))));
        var html = page(writer, post(images, article));
        assertThat(html).satisfies(inOrder("attachment-images", "article-content")).contains("width=\"120\"")
                .as("only a picture: no list of files under the post").doesNotContain("원본 보기", "attachment-files");
        assertThat(fetch(writer, post(images, article) + "/files/" + fileIds(article).get(0) + "/original").statusCode())
                .isEqualTo(404);
    }

    /**
     * The files in the upload folder without their smaller copies (made a little later). Other tests of the same server
     * keep theirs here too, some without their rows any more, so only what a test adds can be told.
     */
    private Set<String> storedNames() throws java.io.IOException {
        // The folder comes with the first upload, which may be this test's.
        Files.createDirectories(uploadDir);
        try (var folders = Files.list(uploadDir)) {
            return folders.filter(Files::isDirectory).flatMap(AttachmentTest::list)
                    .map(path -> path.getFileName().toString().replaceAll("-[ts]$", "")).collect(Collectors.toSet());
        }
    }

    private static java.util.stream.Stream<Path> list(Path directory) {
        try {
            return new ArrayList<>(Files.list(directory).toList()).stream();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void downloadNeedsItsOwnPermission() throws Exception {
        long article = postWith(locked, "잠긴 파일", List.of(text("secret.txt", "s")));
        var reader = member("att-reader");
        assertThat(page(reader, post(locked, article))).contains("secret.txt", "이 게시판의 첨부 파일을 받을 권한이 없습니다.")
                .doesNotContain("/files/" + fileIds(article).get(0) + "\"");
        assertThat(fetch(reader, post(locked, article) + "/files/" + fileIds(article).get(0)).statusCode()).isEqualTo(403);
        assertThat(downloads(fileIds(article).get(0), "DOWNLOAD")).isZero();
    }

    @Test
    void editingRemovesAndAddsFilesAndDeletingThePostKeepsTheHistory() throws Exception {
        var writer = member("att-writer");
        long article = postWith(files, "고칠 글", List.of(text("one.txt", "1"), text("two.txt", "2")));
        var ids = fileIds(article);
        var paths = jdbcTemplate.queryForList("SELECT stored_name FROM article_attachments WHERE article_id = ?",
                String.class, article).stream().map(name -> uploadDir.resolve(name.substring(0, 2)).resolve(name)).toList();
        assertThat(paths).allMatch(Files::exists);

        var edit = post(files, article) + "/edit";
        var tooMany = submitMultipart(writer, edit, edit, Map.of("title", "고친 글", "content", "내용"),
                List.of(text("three.txt", "3"), text("four.txt", "4")));
        assertThat(tooMany.body()).contains("파일은 3개까지 첨부할 수 있습니다.");

        var fields = new LinkedHashMap<String, Object>();
        fields.put("title", "고친 글");
        fields.put("content", "내용");
        fields.put("removeFiles", List.of(ids.get(0)));
        assertThat(submitMultipart(writer, edit, edit, fields, List.of(text("three.txt", "3"))).statusCode()).isEqualTo(302);
        assertThat(jdbcTemplate.queryForList("SELECT original_name FROM article_attachments WHERE article_id = ? ORDER BY position",
                String.class, article)).containsExactly("two.txt", "three.txt");
        assertThat(paths.get(0)).doesNotExist();
        assertThat(page(writer, edit)).contains("two.txt", "three.txt", "name=\"removeFiles\"");

        var reader = member("att-reader");
        var kept = fileIds(article).get(0);
        assertThat(fetch(reader, post(files, article) + "/files/" + kept).statusCode()).isEqualTo(200);
        assertThat(location(submitForm(writer, post(files, article), post(files, article) + "/delete", Map.of())))
                .contains("?deleted");
        assertThat(fileIds(article)).isEmpty();
        assertThat(paths.get(1)).doesNotExist();
        assertThat(downloads(kept, "DOWNLOAD")).isEqualTo(1);
    }

    @Test
    void administratorsSeeTheHistoryAndAPurgedMemberIsForgotten() throws Exception {
        long article = postWith(files, "기록 글", List.of(text("log.txt", "l")));
        var fileId = fileIds(article).get(0);
        assertThat(fetch(member("att-leaver"), post(files, article) + "/files/" + fileId).statusCode()).isEqualTo(200);

        var admin = browser();
        login(admin, "att-admin", PASSWORD);
        var html = page(admin, "/admin/attachment-downloads?board=" + files.getId());
        assertThat(html).contains("다운로드 기록", "log.txt", "첨****", USER_AGENT).doesNotContain("첨부떠날이", "127.0.0.1");
        assertThat(html).contains("href=\"" + post(files, article) + "\"");

        var leaver = userRepository.findByUsername("att-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "att-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attachment_downloads WHERE attachment_id = ? "
                + "AND user_id IS NULL", Integer.class, fileId)).isEqualTo(1);
    }

    /**
     * Files no row has, left by a server stopped between writing a file and saving its post, go with the weekly
     * cleanup; files in use, their copies, new files and files the site did not name stay.
     */
    @Test
    void theFolderCleanupRemovesFilesNoPostHas(@Autowired com.javaboard.service.attachment.AttachmentFolderCleanup cleanup)
            throws Exception {
        long article = postWith(files, "정리 남는 글", List.of(text("keep.txt", "남는 파일")));
        var used = jdbcTemplate.queryForObject("SELECT stored_name FROM article_attachments WHERE article_id = ?",
                String.class, article);
        var orphan = "0123456789abcdef0123456789abcdef";
        var fresh = "fedcba9876543210fedcba9876543210";
        var folder = Files.createDirectories(uploadDir.resolve("01"));
        var usedFile = uploadDir.resolve(used.substring(0, 2)).resolve(used);
        var usedSmall = usedFile.resolveSibling(used + "-s");
        var orphanFile = folder.resolve(orphan);
        var orphanCopy = folder.resolve(orphan + "-t");
        var halfWritten = folder.resolve("upload-123.part");
        var foreign = folder.resolve("readme.txt");
        var freshFile = Files.createDirectories(uploadDir.resolve("fe")).resolve(fresh);
        for (var file : List.of(usedSmall, orphanFile, orphanCopy, halfWritten, foreign, freshFile)) {
            Files.writeString(file, "x");
        }
        var old = java.nio.file.attribute.FileTime.from(Instant.now().minus(java.time.Duration.ofDays(2)));
        for (var file : List.of(usedFile, usedSmall, orphanFile, orphanCopy, halfWritten, foreign)) {
            Files.setLastModifiedTime(file, old);
        }
        try {
            assertThat(cleanup.removeUnusedChangedBefore(Instant.now().minus(java.time.Duration.ofDays(1)))).isEqualTo(3);
            assertThat(orphanFile).doesNotExist();
            assertThat(orphanCopy).doesNotExist();
            assertThat(halfWritten).doesNotExist();
            assertThat(usedFile).exists();
            assertThat(usedSmall).exists();
            assertThat(foreign).exists();
            assertThat(freshFile).exists();
        } finally {
            Files.deleteIfExists(usedSmall);
            Files.deleteIfExists(foreign);
            Files.deleteIfExists(freshFile);
        }
    }
}
