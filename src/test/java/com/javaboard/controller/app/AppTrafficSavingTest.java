package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What the app asks for most is small: one answer for both unread numbers, and few headers. Usernames start with "appsave-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppTrafficSavingTest extends BoardWebTest {

    private static final String UNREAD = "/api/v1/me/unread";

    private String token;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("appsave-member", "아낀회원"));
        token = appToken("appsave-member", PASSWORD);
    }

    @Test
    void bothUnreadNumbersComeInOneAnswer() throws Exception {
        assertThat(appCall("GET", UNREAD, token, null).body()).isEqualTo("{\"notifications\":0,\"messages\":0}");

        var sent = appCall("POST", "/api/v1/messages", token,
                "{\"recipients\":[\"아낀회원\"],\"title\":\"나에게\",\"content\":\"안 읽은 쪽지\"}");
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);

        var both = appCall("GET", UNREAD, token, null).body();
        assertThat(JsonPath.<Integer>read(both, "$.messages")).isEqualTo(1)
                .isEqualTo(JsonPath.<Integer>read(appCall("GET", "/api/v1/messages/unread-count", token, null).body(), "$.unread"));
        assertThat(JsonPath.<Integer>read(both, "$.notifications"))
                .isEqualTo(JsonPath.<Integer>read(appCall("GET", "/api/v1/notifications/unread-count", token, null).body(), "$.unread"));
    }

    @Test
    void anAnswerIsNotKeptAndSendsNoHeaderThatOnlyAPageNeeds() throws Exception {
        for (var path : List.of(UNREAD, "/api/v1/home", "/api/v1/nothing-here")) {
            var headers = appCall("GET", path, token, null).headers();
            assertThat(headers.allValues("Cache-Control")).containsExactly("no-store");
            assertThat(headers.firstValue("X-Content-Type-Options")).contains("nosniff");
            assertThat(headers.map()).doesNotContainKeys("pragma", "expires", "x-xss-protection", "x-frame-options", "set-cookie");
        }
    }
}
