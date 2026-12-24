package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the tests of 사이트 모음 share: a super administrator who makes them and changes any in the admin area, managers who sign
 * in to the site and change their own there, and what both press.
 */
abstract class SiteCollectionWebTest extends CollectionWebTest {

    static final String API = "/api/admin/site-collections";
    static final String ADMIN_PASSWORD = "Site-collection1!";

    @Autowired
    AdminUserRepository adminUsers;

    /** Who is signed in to the admin area: their screen of a collection is there. */
    private final Set<HttpClient> administrators = Collections.newSetFromMap(new IdentityHashMap<>());

    /** A super administrator, signed in to the admin area. */
    HttpClient superAdministrator(String username) throws Exception {
        if (userRepository.findByUsername(username).isEmpty()) {
            adminUsers.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(ADMIN_PASSWORD))),
                    AdminRole.SUPER_ADMIN));
        }
        return administrator(username);
    }

    HttpClient administrator(String username) throws Exception {
        var client = browser();
        login(client, username, passwordOf(username));
        administrators.add(client);
        return client;
    }

    private String passwordOf(String username) {
        return adminUsers.findByUser_Id(userRepository.findByUsername(username).orElseThrow().getId())
                .filter(admin -> admin.getAdminRole() == AdminRole.SUPER_ADMIN).isPresent() ? ADMIN_PASSWORD : PASSWORD;
    }

    HttpResponse<String> api(HttpClient client, String method, String path, String json) throws Exception {
        var request = request(path).header("X-XSRF-TOKEN", xsrfToken(client))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Makes a collection given to {@code manager} (a username, {@code null} for nobody) and gives its id. */
    long make(HttpClient admin, String title, String manager) throws Exception {
        var made = api(admin, "POST", API, "{\"title\":\"%s\",\"manager\":%s}".formatted(title,
                manager == null ? "null" : "\"" + manager + "\""));
        assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
        return JsonPath.<Number>read(made.body(), "$.id").longValue();
    }

    /** The screen a collection is changed on, for its manager on the site or for a super administrator. */
    String desk(HttpClient client, long id) {
        return (administrators.contains(client) ? "/admin/site-collections/" : "/my/site-collections/") + id;
    }

    /** Presses a button of the collection's screen and gives the page it comes back to. */
    String press(HttpClient client, long id, String action, Map<String, String> fields) throws Exception {
        var sent = submitForm(client, desk(client, id), desk(client, id) + action, fields);
        return page(client, location(sent).replaceFirst("#.*", ""));
    }

    String pick(HttpClient client, long id, Board board, long article) throws Exception {
        return press(client, id, "/posts", Map.of("code", board.getCode(), "articleId", String.valueOf(article)));
    }

    void openSite(HttpClient client, long id, boolean open) throws Exception {
        press(client, id, "/open", Map.of("open", String.valueOf(open)));
    }

    /** The public address of a site collection. */
    String siteAddress(long id) {
        return "/site-collections/" + jdbcTemplate.queryForObject("SELECT c.public_key FROM post_collections c JOIN site_collections s "
                + "ON s.collection_id = c.id WHERE s.id = ?", String.class, id);
    }

    void takeDown(HttpClient author, Board board, long article) throws Exception {
        submitForm(author, post(board, article), "/my/site-collections/takedown",
                Map.of("board", board.getCode(), "id", String.valueOf(article)));
    }

    void allowAgain(HttpClient author, Board board, long article) throws Exception {
        submitForm(author, post(board, article), "/my/site-collections/allow",
                Map.of("board", board.getCode(), "id", String.valueOf(article)));
    }
}
