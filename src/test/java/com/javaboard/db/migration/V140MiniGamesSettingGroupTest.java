package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** V140 splits a site's group "출석·미니 게임" in two, keeping the values and the order administrators chose. */
class V140MiniGamesSettingGroupTest extends SettingGroupMigrationTestSupport {

    V140MiniGamesSettingGroupTest() {
        super("139", "140");
    }

    @Test
    void theMiniGamesGetTheirOwnGroupRightAfterAttendance() {
        var migrate = site("v140-split", "포인트", "출석·미니 게임", "로그인·계정 보안", "회원");
        settings("출석·미니 게임", "attendance.mode", "minigame.snail.max_bet", "attendance.enabled",
                "minigame.comment_bot.enabled", "minigame.snail.enabled");
        settings("회원", "minigame.snail.snails");

        migrate.run();

        assertThat(groups()).containsExactly("포인트", "출석체크", "미니 게임", "로그인·계정 보안", "회원");
        assertThat(keysIn("출석체크")).containsExactly("attendance.mode", "attendance.enabled");
        assertThat(keysIn("미니 게임")).containsExactly("minigame.snail.max_bet", "minigame.comment_bot.enabled",
                "minigame.snail.enabled");
        assertThat(keysIn("회원")).as("moved there by an administrator").containsExactly("minigame.snail.snails");
        assertThat(value("attendance.mode")).isEqualTo("값 attendance.mode");
    }

    @Test
    void namesAlreadyTakenAndARenamedGroupAreLeftAlone() {
        var migrate = site("v140-taken", "출석체크", "출석·미니 게임", "미니 게임");
        settings("출석·미니 게임", "attendance.mode", "minigame.snail.enabled");
        migrate.run();
        assertThat(groups()).containsExactly("출석체크", "출석·미니 게임", "미니 게임");
        assertThat(keysIn("미니 게임")).containsExactly("minigame.snail.enabled");

        migrate = site("v140-renamed", "놀이", "회원");
        settings("놀이", "attendance.mode", "minigame.snail.enabled");
        migrate.run();
        assertThat(groups()).containsExactly("놀이", "회원");
        assertThat(keysIn("놀이")).containsExactly("attendance.mode", "minigame.snail.enabled");
    }

    @Test
    void aNewDatabaseHasNothingToSplit() {
        site("v140-new").run();
        assertThat(groups()).isEmpty();
    }
}
