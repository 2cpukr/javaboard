package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.service.member.level.MemberLevels;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Member levels on the boards: a list may be open while reading needs a level, writing may need a higher one,
 * level-1 members count as visitors (and may not vote or send messages), and the level shows next to nicknames
 * while the site setting is on. Usernames start with "lvb-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberLevelBoardTest extends BoardWebTest {

    private Board open;
    private Board listed;

    @BeforeAll
    void seed() {
        members(Map.of("lvb-writer", "레벨쓴이", "lvb-low", "레벨낮음", "lvb-high", "레벨높음", "lvb-reader", "레벨독자"));
        jdbcTemplate.update("UPDATE users SET member_level = 1 WHERE username = 'lvb-low'");
        jdbcTemplate.update("UPDATE users SET member_level = 5 WHERE username = 'lvb-high'");
        var group = openGroup("lvb_group", "레벨 그룹");
        open = boardRepository.save(new Board(group, "lvb_open", new BoardSettings("레벨 열림", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, true, true), true)));
        listed = board(group, "lvb_list", "레벨 목록", true);
        allow("BOARD", listed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", listed.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", listed.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "3");
    }

    @AfterEach
    void showLevels() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", MemberLevels.SHOW_KEY);
    }

    @Test
    void visitorsSeeTheListButSignInToReadAndWritingNeedsItsLevel() throws Exception {
        long id = write(member("lvb-high"), listed, "레벨 목록 글", "레벨 본문");
        var visitor = browser();
        assertThat(page(visitor, "/boards/lvb_list")).contains("레벨 목록 글");
        var refused = get(visitor, "/boards/lvb_list/" + id);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("href=\"/login\"").doesNotContain("레벨 본문");

        var reader = member("lvb-reader");
        assertThat(page(reader, "/boards/lvb_list/" + id)).contains("레벨 본문");
        assertThat(get(reader, "/boards/lvb_list/write").statusCode()).as("level 2 < 3").isEqualTo(403);
    }

    @Test
    void levelOneMembersAreTreatedAsVisitors() throws Exception {
        long id = write(member("lvb-high"), listed, "제재 회원이 못 볼 글", "본문");
        long votable = write(member("lvb-writer"), open, "추천 받을 글", "본문");
        var low = member("lvb-low");
        assertThat(page(low, "/boards/lvb_list")).contains("제재 회원이 못 볼 글");
        assertThat(get(low, "/boards/lvb_list/" + id).statusCode()).isEqualTo(403);
        assertThat(get(low, "/boards/lvb_open/write").statusCode()).isEqualTo(403);

        submitForm(low, "/boards/lvb_open/" + votable, "/boards/lvb_open/" + votable + "/vote", Map.of("type", "UP"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_votes WHERE article_id = ?", Integer.class,
                votable)).isZero();

        var message = get(low, "/messages/write");
        assertThat(message.statusCode()).as("no messages at all for level 1").isEqualTo(403);
        assertThat(message.body()).contains(MemberLevelGuard.RESTRICTED);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages m JOIN users u ON u.id = m.sender_id "
                + "WHERE u.username = 'lvb-low'", Integer.class)).isZero();
    }

    @Test
    void theLevelShowsNextToNicknamesWhileTheSettingIsOn() throws Exception {
        long id = write(member("lvb-high"), open, "레벨 보이는 글", "본문");
        assertThat(page(browser(), "/boards/lvb_open")).contains("data-level=\"5\"", ">레벨 5</span>");
        assertThat(page(browser(), "/boards/lvb_open/" + id)).contains("data-level=\"5\"");

        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", MemberLevels.SHOW_KEY);
        assertThat(page(browser(), "/boards/lvb_open")).contains("레벨 보이는 글").doesNotContain("level-mark");
    }
}
