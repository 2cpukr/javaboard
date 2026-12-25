package com.javaboard.config.session;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.controller.site.SignedInController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site keeps its sessions through {@link LightSessions}: a page writes the last access only when the noted one is a
 * minute old, and a session still ends when it is idle for its time or removed. Usernames start with "lsess-".
 */
class LightSessionsWebTest extends BoardWebTest {

    private static final long IDLE_MILLIS = Duration.ofMinutes(30).toMillis();

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessions;

    /** As if the member's last page was this long ago. */
    private long lastAccess(String username, Duration ago) {
        long at = Instant.now().minus(ago).toEpochMilli();
        assertThat(jdbcTemplate.update("UPDATE SPRING_SESSION SET LAST_ACCESS_TIME = ?, EXPIRY_TIME = ? WHERE PRINCIPAL_NAME = ?",
                at, at + IDLE_MILLIS, username)).isEqualTo(1);
        return at;
    }

    private long stored(String column, String username) {
        return jdbcTemplate.queryForObject("SELECT " + column + " FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Long.class, username);
    }

    private boolean signedIn(HttpClient client) throws Exception {
        return get(client, "/my/articles").statusCode() == 200;
    }

    @Test
    void aPageNotesTheLastAccessOnceAMinute() throws Exception {
        assertThat(sessions).isInstanceOf(LightSessions.class);
        members(Map.of("lsess-reader", "세션독자"));
        var reader = member("lsess-reader");

        long recent = lastAccess("lsess-reader", Duration.ofSeconds(20));
        assertThat(signedIn(reader)).isTrue();
        assertThat(stored("LAST_ACCESS_TIME", "lsess-reader")).as("noted less than a minute ago").isEqualTo(recent);

        long before = lastAccess("lsess-reader", Duration.ofMinutes(20));
        assertThat(signedIn(reader)).isTrue();
        long noted = stored("LAST_ACCESS_TIME", "lsess-reader");
        assertThat(noted).isGreaterThan(before + Duration.ofMinutes(19).toMillis());
        assertThat(stored("EXPIRY_TIME", "lsess-reader")).as("another half hour from this page").isEqualTo(noted + IDLE_MILLIS);
    }

    /** What the post form asks while a long text is typed ({@code site-ui/stay-signed-in.js}). */
    @Test
    void askingWhetherOneIsSignedInKeepsTheSession() throws Exception {
        members(Map.of("lsess-typing", "세션쓰는이"));
        var typing = member("lsess-typing");
        long before = lastAccess("lsess-typing", Duration.ofMinutes(29));
        var kept = ask(typing);
        assertThat(kept.statusCode()).isEqualTo(200);
        assertThat(kept.body()).isEqualTo("{\"signedIn\":true}");
        assertThat(stored("LAST_ACCESS_TIME", "lsess-typing")).isGreaterThan(before + Duration.ofMinutes(28).toMillis());

        lastAccess("lsess-typing", Duration.ofMinutes(31));
        assertThat(ask(typing).statusCode()).as("too late").isEqualTo(401);
        assertThat(ask(browser()).statusCode()).as("a visitor").isEqualTo(401);
    }

    private HttpResponse<String> ask(HttpClient client) throws Exception {
        return client.send(request(SignedInController.PATH).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anIdleOrRemovedSessionIsSignedOut() throws Exception {
        members(Map.of("lsess-idle", "세션쉼", "lsess-ended", "세션끝"));
        var idle = member("lsess-idle");
        assertThat(signedIn(idle)).isTrue();
        lastAccess("lsess-idle", Duration.ofMinutes(31));
        assertThat(signedIn(idle)).isFalse();

        var ended = member("lsess-ended");
        assertThat(signedIn(ended)).isTrue();
        sessions.findByPrincipalName("lsess-ended").keySet().forEach(sessions::deleteById);
        assertThat(signedIn(ended)).isFalse();
    }
}
