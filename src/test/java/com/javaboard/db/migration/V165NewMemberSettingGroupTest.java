package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** V165 moves what applies to new members only into the group "새 회원", values unchanged. */
class V165NewMemberSettingGroupTest extends SettingGroupMigrationTestSupport {

    V165NewMemberSettingGroupTest() {
        super("164", "165");
    }

    @Test
    void newMembersGetTheirOwnGroupInTheStartingOrder() {
        var migrate = site("v165-split", "첨부·이미지", "작성 제한·금지어", "신고·차단", "회원");
        settings("작성 제한·금지어", "posting.article_limits", "posting.article_new_member_limits", "posting.article_wait",
                "posting.comment_new_member_limits", "posting.comment_wait", "posting.message_wait",
                "posting.new_member_days", "word_filter.nickname");
        settings("신고·차단", "block.enabled", "block.member_days", "report.daily_limit", "report.member_days");
        settings("회원", "posting.new_member_message_daily_limit");

        migrate.run();

        assertThat(groups()).containsExactly("첨부·이미지", "작성 제한·금지어", "새 회원", "신고·차단", "회원");
        assertThat(keysIn("작성 제한·금지어")).containsExactly("posting.article_limits", "word_filter.nickname");
        assertThat(keysIn("새 회원")).containsExactly("posting.article_wait", "posting.comment_wait",
                "posting.message_wait", "report.member_days", "block.member_days", "posting.new_member_days",
                "posting.article_new_member_limits", "posting.comment_new_member_limits");
        assertThat(keysIn("신고·차단")).containsExactly("block.enabled", "report.daily_limit");
        assertThat(keysIn("회원")).as("moved there by an administrator")
                .containsExactly("posting.new_member_message_daily_limit");
        assertThat(value("posting.article_wait")).isEqualTo("값 posting.article_wait");
    }

    @Test
    void aGroupOfThatNameIsUsedAndARenamedGroupIsLeftAlone() {
        var migrate = site("v165-taken", "새 회원", "작성 제한·금지어");
        settings("작성 제한·금지어", "posting.article_limits", "posting.article_wait");
        migrate.run();
        assertThat(groups()).containsExactly("새 회원", "작성 제한·금지어");
        assertThat(keysIn("새 회원")).containsExactly("posting.article_wait");

        migrate = site("v165-renamed", "도배 막기", "신고·차단");
        settings("신고·차단", "report.member_days");
        settings("도배 막기", "posting.article_limits", "posting.article_wait");
        migrate.run();
        assertThat(groups()).containsExactly("도배 막기", "신고·차단");
        assertThat(keysIn("신고·차단")).as("no group to move to").containsExactly("report.member_days");
        assertThat(keysIn("도배 막기")).containsExactly("posting.article_limits", "posting.article_wait");
    }

    @Test
    void aNewDatabaseHasNothingToMove() {
        site("v165-new").run();
        assertThat(groups()).isEmpty();
    }
}
