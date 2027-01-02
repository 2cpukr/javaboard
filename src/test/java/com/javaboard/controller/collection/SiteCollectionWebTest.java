package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
 * What the tests of the site's 모음 share: a super administrator who says who manages it and changes it in the admin area, its managers, who sign
 * in to the site and change it there, and what both press.
 */
abstract class SiteCollectionWebTest extends CollectionWebTest {

    static final String MANAGERS = "/api/admin/site-collections/managers";
    static final String ADMIN_LIST = "/admin/site-collections";
    static final String ADMIN_DESK = ADMIN_LIST + "/desk";
    static final String DESK = "/my/moum";
    static final String SITE = "/moum/";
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

    /** The one 모음 is shared by every test class: each test starts with it empty, closed and looked after by nobody. */
    @BeforeEach
    @AfterAll
    void emptyIt() {
        jdbcTemplate.update("DELETE FROM site_collection_managers");
        jdbcTemplate.update("DELETE FROM site_collection_takedowns");
        jdbcTemplate.update("DELETE FROM post_collection_items WHERE collection_id IN (SELECT collection_id FROM site_collections)");
        jdbcTemplate.update("UPDATE site_collections SET title = '회원들이 남긴 좋은 글', intro = ''");
        jdbcTemplate.update("UPDATE post_collections SET is_open = FALSE, style = 'TILES', theme = NULL, theme_colors = NULL, footer_doc = NULL "
                + "WHERE member_id IS NULL");
    }

    HttpResponse<String> addManager(HttpClient admin, String member) throws Exception {
        return api(admin, "POST", MANAGERS, "{\"member\":\"" + member + "\"}");
    }

    /** Makes the members 모음 관리자. */
    void managers(HttpClient admin, String... usernames) throws Exception {
        for (var username : usernames) {
            var added = addManager(admin, username);
            assertThat(added.statusCode()).as(added.body()).isEqualTo(204);
        }
    }

    HttpResponse<String> removeManager(HttpClient admin, String username) throws Exception {
        return api(admin, "DELETE", MANAGERS + "/" + userId(username), null);
    }

    /** The screen it is changed on, for its managers on the site or for an administrator. */
    String desk(HttpClient client) {
        return administrators.contains(client) ? ADMIN_DESK : DESK;
    }

    /** Presses a button of that screen and gives the page it comes back to. */
    String press(HttpClient client, String action, Map<String, String> fields) throws Exception {
        var sent = submitForm(client, desk(client), desk(client) + action, fields);
        return page(client, location(sent).replaceFirst("#.*", ""));
    }

    String pick(HttpClient client, Board board, long article) throws Exception {
        return press(client, "/posts", Map.of("code", board.getCode(), "articleId", String.valueOf(article)));
    }

    void openSite(HttpClient client, boolean open) throws Exception {
        press(client, "/open", Map.of("open", String.valueOf(open)));
    }

    void takeDown(HttpClient author, Board board, long article) throws Exception {
        submitForm(author, post(board, article), "/my/moum/takedown",
                Map.of("board", board.getCode(), "id", String.valueOf(article)));
    }

    void allowAgain(HttpClient author, Board board, long article) throws Exception {
        submitForm(author, post(board, article), "/my/moum/allow",
                Map.of("board", board.getCode(), "id", String.valueOf(article)));
    }
}
