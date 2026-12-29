package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.support.TestPictures;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import org.springframework.http.HttpHeaders;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Seeding boards and members, and writing posts over HTTP, for the public board tests. */
public abstract class BoardWebTest extends WebIntegrationTest {

    protected static final String PASSWORD = "Board!pass1";
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Pattern POST_ID = Pattern.compile("/boards/[a-z_]+/(\\d+)$");

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected BoardGroupRepository groupRepository;

    @Autowired
    protected BoardRepository boardRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected TransactionTemplate transactionTemplate;

    @Autowired
    protected EntityManager entityManager;

    @Autowired
    protected ThumbnailQueue thumbnailQueue;

    /** Members with profiles: username → nickname. */
    protected void members(Map<String, String> nicknames) {
        members().members(PASSWORD, nicknames);
    }

    /** An active group whose boards everyone reads and members write, reply to and comment on. */
    protected BoardGroup openGroup(String code, String name) {
        var group = groupRepository.save(new BoardGroup(code, name, 0, true));
        grantDefaults("BOARD_GROUP", group.getId());
        return group;
    }

    /** Everyone (level 1) LIST/READ, members (level 2) WRITE/REPLY/COMMENT on the resource. */
    protected void grantDefaults(String type, Long id) {
        allow(type, id, AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow(type, id, AclPermission.READ, AclSubjectType.LEVEL, "1");
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.REPLY, AclPermission.COMMENT}) {
            allow(type, id, permission, AclSubjectType.LEVEL, "2");
        }
    }

    protected Board board(BoardGroup group, String code, String name, boolean active) {
        return board(group, code, name, active, DeletedCommentDisplay.SHOW_TEXT);
    }

    protected Board board(BoardGroup group, String code, String name, boolean active, DeletedCommentDisplay display) {
        return boardRepository.save(new Board(group, code, new BoardSettings(name, null, 5, display, 0, active)));
    }

    protected void allow(String type, Long id, AclPermission permission, AclSubjectType subject, String key) {
        aclPolicyRepository.save(AclPolicy.allow(type, String.valueOf(id), permission, subject, key));
    }

    protected String userId(String username) {
        return String.valueOf(userRepository.findByUsername(username).orElseThrow().getId());
    }

    protected HttpClient member(String username) throws Exception {
        var client = browser();
        loginMember(client, username, PASSWORD);
        return client;
    }

    /** A signed-in member who has also confirmed who they are, as the first change of 내 정보 asks. */
    protected HttpClient confirmedMember(String username) throws Exception {
        var client = member(username);
        confirmIdentity(client, PASSWORD);
        return client;
    }

    protected long write(HttpClient client, Board board, String title, String content) throws Exception {
        return write(client, board, title, content, false);
    }

    protected long write(HttpClient client, Board board, String title, String content, boolean notice) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        return postId(submitForm(client, path, path, fields(title, content, notice)));
    }

    protected HttpResponse<String> sendWithPoll(HttpClient client, Board board, String title, Map<String, ?> poll) throws Exception {
        return sendWith(client, board, title, "poll", poll);
    }

    /** Sends a new post with a {@code poll} or {@code giveaway}, whose own fields {@code values} holds, as the post form does (site-ui/post-part.js). */
    protected HttpResponse<String> sendWith(HttpClient client, Board board, String title, String kind, Map<String, ?> values)
            throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        var fields = new LinkedHashMap<String, Object>(fields(title, title + "의 본문", false));
        values.forEach((name, value) -> fields.put(kind + "." + name, value));
        return submitForm(client, path, path, fields);
    }

    protected long reply(HttpClient client, Board board, long parent, String title) throws Exception {
        var path = "/boards/" + board.getCode() + "/" + parent + "/reply";
        return postId(submitForm(client, path, path, fields(title, "답글 내용", false)));
    }

    protected static Map<String, String> fields(String title, String content, boolean notice) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("title", title);
        fields.put("content", content);
        if (notice) {
            fields.put("notice", "true");
        }
        return fields;
    }

    /** Sends the web editor's picture as the editor does, its smaller copies made; its number. */
    protected long editorImage(HttpClient client, Board board, byte[] picture) throws Exception {
        var path = "/boards/" + board.getCode();
        var sent = submitMultipart(client, path + "/write", path + "/images", Map.of(),
                List.of(new Part("file", "사진.png", "image/png", picture)), request(path + "/images"));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(200);
        makeTheCopiesLeft();
        return JsonPath.<Number>read(sent.body(), "$.id").longValue();
    }

    /**
     * Makes the pictures' waiting smaller copies here, and waits for one a worker of the upload has taken meanwhile. A page
     * waits only a second for it in tests, too short for the first one a slow machine makes, and shows the picture as uploaded.
     */
    protected void makeTheCopiesLeft() throws InterruptedException {
        thumbnailQueue.work();
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM thumbnail_jobs", Integer.class) > 0
                && Instant.now().isBefore(giveUp)) {
            Thread.sleep(20);
        }
    }

    /** The form of a post written in the web editor that holds the picture alone. */
    protected static Map<String, String> pictureFields(String title, long image) {
        var fields = fields(title, "글자", false);
        fields.put("contentDoc", "{\"type\":\"doc\",\"content\":[{\"type\":\"image\",\"attrs\":{\"id\":" + image + "}}]}");
        return fields;
    }

    protected static long postId(HttpResponse<String> response) {
        var matcher = POST_ID.matcher(location(response));
        assertThat(matcher.find()).as(location(response)).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    /** The page's HTML, which must load with 200. */
    protected String page(HttpClient client, String path) throws Exception {
        var response = get(client, path);
        assertThat(response.statusCode()).as(path + "\n" + response.body()).isEqualTo(200);
        return response.body();
    }

    /** What the board's list says at this question (1:1 문의, 상담 문의): 답변 대기 or 답변 완료. */
    protected String answerState(HttpClient client, Board board, long question) throws Exception {
        var list = "/boards/" + board.getCode();
        var row = page(client, list);
        row = row.substring(row.indexOf("href=\"" + list + "/" + question + "\""));
        row = row.substring(row.indexOf("answer-state"));
        return row.substring(row.indexOf('>') + 1, row.indexOf('<'));
    }

    /** The page as a visitor with their own browser (User-Agent), e.g. another reader from the same address. */
    protected String pageAsVisitor(String userAgent, String path) throws Exception {
        var response = browser().send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, userAgent).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        return response.body();
    }

    /** A file part of a multipart form; without a file name, a value part of that content type (e.g. JSON). */
    public record Part(String name, String fileName, String type, byte[] content) {
    }

    /** A member app request ({@code /api/v1}) posting the parts as multipart/form-data with the access token. */
    protected HttpResponse<String> appMultipart(String method, String path, String accessToken, List<Part> parts)
            throws Exception {
        var boundary = "----app" + System.nanoTime();
        var body = new ByteArrayOutputStream();
        writeParts(body, boundary, parts);
        return send(request(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
                .method(method, HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())));
    }

    /** The parts and the closing boundary. */
    protected static void writeParts(ByteArrayOutputStream body, String boundary, List<Part> parts) {
        for (var part : parts) {
            body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + part.name() + "\""
                    + (part.fileName() == null ? "" : "; filename=\"" + part.fileName() + "\"")
                    + "\r\nContent-Type: " + part.type() + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.writeBytes(part.content());
            body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    }

    /** A black PNG picture of the given size. */
    protected static byte[] png(int width, int height) {
        return TestPictures.png(width, height);
    }

    /** Opens {@code pagePath}, takes its CSRF token and posts the fields and files as multipart/form-data. */
    protected HttpResponse<String> submitMultipart(HttpClient client, String pagePath, String actionPath,
                                                 Map<String, ?> fields, List<Part> parts) throws Exception {
        return submitMultipart(client, pagePath, actionPath, fields, parts, htmlRequest(actionPath));
    }

    /** As above, sent with {@code request} (e.g. one that accepts JSON). */
    protected HttpResponse<String> submitMultipart(HttpClient client, String pagePath, String actionPath,
                                                 Map<String, ?> fields, List<Part> parts, HttpRequest.Builder request)
            throws Exception {
        var csrf = CSRF.matcher(page(client, pagePath));
        assertThat(csrf.find()).isTrue();
        var boundary = "----javaboard" + System.nanoTime();
        var body = new ByteArrayOutputStream();
        var all = new LinkedHashMap<String, Object>(fields);
        all.put("_csrf", csrf.group(1));
        for (var field : all.entrySet()) {
            for (Object value : field.getValue() instanceof List<?> values ? values : List.of(field.getValue())) {
                body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field.getKey()
                        + "\"\r\n\r\n" + value + "\r\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        writeParts(body, boundary, parts);
        return client.send(request
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
    }
}
