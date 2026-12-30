package com.javaboard.controller.minigame.vote;

import com.javaboard.service.minigame.vote.DailyVoteSettings;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The daily vote in the member app: the web's rules, nothing only administrators do. Usernames start with "voteapp-". */
class AppDailyVoteTest extends DailyVoteWebTest {

    private static final String API = "/api/v1/games/vote";

    @BeforeAll
    void seed() {
        members(Map.of("voteapp-one", "앱하나", "voteapp-two", "앱둘", "voteapp-three", "앱셋"));
        open();
    }

    private static <T> T at(HttpResponse<String> answer, String path) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JsonPath.read(answer.body(), path);
    }

    private HttpResponse<String> see(String token, String query) throws Exception {
        return appCall("GET", API + query, token, null);
    }

    /** {@code photos}: the parts with one. */
    private HttpResponse<String> put(String method, String path, String token, String words, String... photos) throws Exception {
        var parts = new ArrayList<>(List.of(new Part("words", null, "application/json", words.getBytes("UTF-8"))));
        for (var photo : photos) {
            parts.add(new Part(photo, "a.png", "image/png", png(900, 600)));
        }
        return appMultipart(method, API + "/candidates" + path, token, parts);
    }

    private static String words(String a, String b) {
        return "{\"choiceA\":\"" + a + "\",\"choiceB\":\"" + b + "\"}";
    }

    @Test
    void theGameIsInTheListAndGoneWhenOff() throws Exception {
        assertThat(JsonPath.<List<String>>read(appCall("GET", "/api/v1/games", null, null).body(), "$[*].key")).contains("vote");
        set(DailyVoteSettings.ENABLED_KEY, "false");
        try {
            assertThat(see(null, "").statusCode()).isEqualTo(404);
            assertThat(appCall("GET", "/api/v1/games", null, null).body()).doesNotContain("\"vote\"");
        } finally {
            set(DailyVoteSettings.ENABLED_KEY, "true");
        }
    }

    @Test
    void howItStandsIsToldOnlyToWhoHasVoted() throws Exception {
        var visitor = see(null, "");
        int vote = at(visitor, "$.today.id");
        assertThat(JsonPath.<Object>read(visitor.body(), "$.today.percentA")).isNull();
        assertThat(JsonPath.<Object>read(visitor.body(), "$.today.total")).isNull();
        var chosen = "{\"vote\":" + vote + ",\"choice\":\"A\"}";
        assertThat(appCall("POST", API, null, chosen).statusCode()).isEqualTo(401);

        var one = appToken("voteapp-one", PASSWORD);
        var voted = appCall("POST", API, one, chosen);
        assertThat(JsonPath.<Integer>read(voted.body(), "$.state.today.percentA")).isEqualTo(100);
        assertThat(JsonPath.<String>read(voted.body(), "$.state.today.mine")).isEqualTo("A");
        assertThat(points("voteapp-one")).isEqualTo(2);
        assertThat(appCall("POST", API, one, chosen).statusCode()).isEqualTo(409);
        assertThat(appCall("POST", API, one, "{\"vote\":" + vote + "}").statusCode()).isEqualTo(400);

        var other = see(appToken("voteapp-two", PASSWORD), "");
        assertThat(JsonPath.<Object>read(other.body(), "$.today.total")).isNull();
        assertThat(other.body()).doesNotContain("votesA");
    }

    @Test
    void aMemberPutsOneUpWithAPhotoChangesItAndTakesItBack() throws Exception {
        var one = appToken("voteapp-one", PASSWORD);
        assertThat(put("POST", "", one, words("", "수랭")).statusCode()).isEqualTo(400);
        var added = put("POST", "", one, words("공랭", "수랭"), "photoA");
        assertThat(JsonPath.<String>read(added.body(), "$.message")).isEqualTo("vs를 올렸습니다.");
        assertThat(JsonPath.<Object>read(added.body(), "$.state.putUpWait.reason")).isEqualTo("vs는 7일에 하나만 올릴 수 있습니다.");
        assertThat(JsonPath.<Boolean>read(added.body(), "$.state.candidates[0].editable")).isTrue();
        int photo = at(added, "$.state.candidates[0].photos[0].id");
        assertThat(get(browser(), API + "/photos/" + photo + "?size=small").statusCode()).isEqualTo(200);
        assertThat(put("POST", "", one, words("맥", "윈도우")).statusCode()).isEqualTo(409);

        long id = candidate("공랭");
        var two = appToken("voteapp-two", PASSWORD);
        assertThat(put("PUT", "/" + id, two, words("남의", "것")).statusCode()).isEqualTo(409);
        var changed = put("PUT", "/" + id, one, "{\"choiceA\":\"공랭\",\"choiceB\":\"일체형 수랭\",\"photoGoneA\":true}");
        assertThat(JsonPath.<String>read(changed.body(), "$.state.candidates[0].b")).isEqualTo("일체형 수랭");
        assertThat(JsonPath.<List<?>>read(changed.body(), "$.state.candidates[0].photos")).isEmpty();
        assertThat(JsonPath.<Integer>read(changed.body(), "$.state.candidates[0].edits")).isEqualTo(1);

        // Recommended as it was before the change: refused.
        assertThat(appCall("POST", API + "/candidates/" + id + "/recommend", two, "{\"on\":true,\"seen\":0}").statusCode()).isEqualTo(409);
        assertThat(appCall("DELETE", API + "/candidates/" + id, two, null).statusCode()).isEqualTo(409);
        var gone = appCall("DELETE", API + "/candidates/" + id, one, null);
        assertThat(JsonPath.<List<?>>read(gone.body(), "$.state.candidates")).isEmpty();
        assertThat(JsonPath.<Object>read(gone.body(), "$.state.putUpWait")).isNull();
    }

    @Test
    void theSameRequestSentAgainPutsUpOne() throws Exception {
        var one = appToken("voteapp-one", PASSWORD);
        var key = "vote-key-0123456789";
        var parts = List.of(new Part("words", null, "application/json", words("서버", "워크스테이션").getBytes("UTF-8")));
        for (int i = 0; i < 2; i++) {
            var boundary = "----again";
            var body = new ByteArrayOutputStream();
            writeParts(body, boundary, parts);
            var sent = send(request(API + "/candidates").header("Authorization", "Bearer " + one).header("Idempotency-Key", key)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())));
            assertThat(JsonPath.<String>read(sent.body(), "$.message")).isEqualTo("vs를 올렸습니다.");
        }
        assertThat(number("SELECT count(*) FROM daily_vote_candidates")).isOne();
    }

    @Test
    void othersRecommendAndReportIt() throws Exception {
        add(member("voteapp-one"), "내연기관", "전기차");
        long id = candidate("내연기관");
        var two = appToken("voteapp-two", PASSWORD);
        give("voteapp-two", 1000);
        var recommended = appCall("POST", API + "/candidates/" + id + "/recommend", two, "{\"on\":true,\"seen\":0}");
        assertThat(JsonPath.<Integer>read(recommended.body(), "$.state.candidates[0].recommends")).isEqualTo(1);
        assertThat(JsonPath.<Boolean>read(recommended.body(), "$.state.candidates[0].recommended")).isTrue();
        assertThat(JsonPath.<Integer>read(appCall("POST", API + "/candidates/" + id + "/recommend", two, "{\"on\":false,\"seen\":0}").body(),
                "$.state.candidates[0].recommends")).isZero();
        assertThat(JsonPath.<String>read(recommended.body(), "$.state.askReport")).startsWith("이 vs를 신고할까요?");
        var reported = appCall("POST", API + "/candidates/" + id + "/report", two, "{\"seen\":0}");
        assertThat(JsonPath.<String>read(reported.body(), "$.message")).isEqualTo("신고했습니다.");
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE id = ?", id)).isOne();
        assertThat(at(see(null, "?missed=true&page=2&past=all"), "$.missed").toString()).isEqualTo("true");
    }

    @Test
    void theAppHasNothingOfTheAdministrators() throws Exception {
        add(member("voteapp-one"), "비밀로", "닫힐 것");
        long id = candidate("비밀로");
        for (var path : List.of("/close", "/open", "/photos")) {
            assertThat(appCall("POST", API + "/candidates/" + id + path, appToken("voteapp-two", PASSWORD), "{}").statusCode()).as(path).isGreaterThanOrEqualTo(400);
        }
        jdbcTemplate.update("UPDATE daily_vote_candidates SET hidden = TRUE WHERE id = ?", id);
        assertThat(see(appToken("voteapp-two", PASSWORD), "").body()).doesNotContain("비밀로\"");
        assertThat(see(appToken("voteapp-one", PASSWORD), "").body()).contains("비밀로\"", "\"closed\":true");
    }
}
