package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The address a member chooses for their collection. Usernames start with "pca-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CollectionAddressTest extends CollectionWebTest {

    private static final String LAST = "id=\"address-last\"";

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("pca-first", "주소먼저", "pca-second", "주소나중", "pca-posts", "주소글있음", "pca-later", "주소늦게",
                "pca_my_id", "주소아이디", "pca-race1", "주소경쟁일", "pca-race2", "주소경쟁이", "pca-closed", "주소닫힘"));
        board = collected(openGroup("pca_group", "주소 그룹"), "pca_board", "주소 게시판");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    /** Sends the form and gives the page it comes back to. */
    private String choose(HttpClient client, String address, boolean confirmed) throws Exception {
        submitForm(client, MINE, MINE + "/address", Map.of("address", address, "confirmed", String.valueOf(confirmed)));
        return page(client, MINE);
    }

    @Test
    void anAddressWithoutPostsIsFreeAgainOnceLeft() throws Exception {
        var first = member("pca-first");
        assertThat(page(first, MINE)).contains("몇 번이든 바꿀 수 있습니다");
        assertThat(choose(first, " Home-Lab ", false)).contains("모음 주소를 저장했습니다.", "value=\"home-lab\"");
        open(first, true);
        assertThat(page(browser(), "/collections/home-lab")).contains("주소먼저의 글 모음");
        var second = member("pca-second");
        assertThat(choose(second, "home-lab", false)).contains("이미 쓰는 주소입니다", "value=\"home-lab\"");

        for (var next : List.of("rack-one", "rack-two", "rack-three")) {
            assertThat(choose(first, next, false)).contains("모음 주소를 저장했습니다.").doesNotContain(LAST, "예전 주소");
        }
        assertThat(get(browser(), "/collections/home-lab").statusCode()).isEqualTo(404);
        assertThat(choose(second, "home-lab", false)).contains("모음 주소를 저장했습니다.");
    }

    @Test
    void withPostsItChangesOnceAndTheOldOnesLeadOn() throws Exception {
        var writer = member("pca-posts");
        long post = write(writer, board, "주소 글", "본문");
        put(writer, board, post);
        open(writer, true);
        var random = address("pca-posts");
        assertThat(page(writer, MINE)).contains("처음 정하는 주소입니다");
        assertThat(choose(writer, "first-name", false)).as("choosing one at all does not count")
                .contains("모음 주소를 저장했습니다.", "앞으로 한 번만 더").doesNotContain(LAST);
        // Taking the posts out gives nothing back.
        submitForm(writer, MINE, MINE + "/posts/" + post + "/delete", Map.of());

        assertThat(choose(writer, "last-name", false)).contains(LAST, "이번이 마지막입니다.", "<b>last-name</b>");
        assertThat(address("pca-posts")).as("asked first").isEqualTo("/collections/first-name");
        assertThat(choose(writer, "last-name", true)).contains("모음 주소를 저장했습니다.", "더 바꿀 수 없습니다", "/collections/first-name")
                .doesNotContain("id=\"address-input\"");
        submitForm(writer, MINE, MINE + "/address", Map.of("address", "one-more", "confirmed", "true"));
        assertThat(address("pca-posts")).isEqualTo("/collections/last-name");

        put(writer, board, post);
        for (var old : List.of(random, "/collections/first-name")) {
            assertThat(location(get(browser(), old))).endsWith("/collections/last-name");
            assertThat(location(get(browser(), old + "/" + post))).endsWith("/collections/last-name/" + post);
        }
        assertThat(page(browser(), "/collections/last-name")).contains("주소 글");
        assertThat(choose(member("pca-later"), "first-name", false)).contains("이미 쓰는 주소입니다");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ab|3~20자", "-abc|3~20자", "abc-|3~20자", "my_place|3~20자", "한글주소|3~20자", "../admin|3~20자",
            "pca-my-id|로그인 아이디는", "PCAMYID|로그인 아이디는", "theme|쓸 수 없는 말", "site-admin|쓸 수 없는 말"})
    void someAddressesAreRefused(String typed, String reason) throws Exception {
        assertThat(choose(member("pca_my_id"), typed, true)).contains(reason).doesNotContain("모음 주소를 저장했습니다.");
    }

    /** Whether somebody has a username must not be told by refusing it. */
    @Test
    void anotherMembersUsernameIsAnAddressLikeAnyOther() throws Exception {
        assertThat(choose(member("pca-second"), "pca-later", false)).contains("모음 주소를 저장했습니다.");
        assertThat(choose(member("pca-second"), "pca-nobody", false)).contains("모음 주소를 저장했습니다.");
    }

    @Test
    void anOldAddressOfAClosedCollectionTellsNothing() throws Exception {
        var member = member("pca-closed");
        put(member, board, write(member, board, "닫힌 주소 글", "본문"));
        choose(member, "closed-one", false);
        choose(member, "closed-two", true);
        var old = get(browser(), "/collections/closed-one");
        assertThat(old.statusCode()).isEqualTo(404);
        assertThat(old.body()).doesNotContain("closed-two");
    }

    @Test
    void twoWhoWantOneAddressAtOnceDoNotBothGetIt() throws Exception {
        var clients = List.of(member("pca-race1"), member("pca-race2"));
        for (var client : clients) {
            open(client, true);
        }
        var statuses = clients.parallelStream().map(client -> {
            try {
                return submitForm(client, MINE, MINE + "/address", Map.of("address", "wanted-one")).statusCode();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        assertThat(statuses).containsOnly(302);
        assertThat(List.of(address("pca-race1"), address("pca-race2"))).containsOnlyOnce("/collections/wanted-one");
    }
}
