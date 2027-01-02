package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.board.home.SiteMenu;
import com.javaboard.service.footer.FooterExtras;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A name that is nothing on this site is refused in the home page's rows, the menu bar and the footer, and told. */
class PlacedNamesTest extends AdminWebTestSupport {

    @Autowired
    private BoardRepository boards;

    @Autowired
    private BoardGroupRepository groups;

    @BeforeAll
    void seedBoards() {
        var group = groups.save(new BoardGroup("placed_group", "배치 그룹", 0, true));
        boards.save(new Board(group, "placed_job", settings(true)));
        boards.save(new Board(group, "placed_shut", settings(false)));
    }

    private static BoardSettings settings(boolean active) {
        return new BoardSettings("배치 게시판", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, active, BoardVoting.OFF, false);
    }

    /** What saving the value says: nothing when it is saved. */
    private String refusal(String key, String value) throws Exception {
        siteSettings().keep(key);
        var body = JsonMapper.shared().writeValueAsString(Map.of("settings", List.of(Map.of("settingKey", key, "settingValue", value))));
        var response = sendJson("PUT", PATH + "/values", "test-admin", "test-password", body);
        if (response.statusCode() == 204) {
            return "";
        }
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        return JsonPath.<List<String>>read(response.body(), "$.errors['settings[0].settingValue']").getFirst();
    }

    private static String noBoard(String code) {
        return "\"" + code + "\": 없는 게시판입니다. 게시판 영문 주소를 확인하세요.";
    }

    @Test
    void theHomePagesRowsNameOnlyWhatIsThere() throws Exception {
        assertThat(refusal(HomeLayout.ROWS, "recent 5 | placed_job 10\nplaced_jobs | recent2\n\nplaced_none 3\n| placed_jobs\nbanner:placed_no"))
                .isEqualTo(noBoard("placed_jobs") + "\n" + noBoard("placed_none")
                        + "\n\"banner:placed_no\": 표시 위치가 \"첫 화면 상자 사이\"인 배너 그룹 중에 없는 코드입니다.");
        assertThat(refusal(HomeLayout.ROWS, "recent | popular\nrecent2 20\npopular2\nlinks\nplaced_job | placed_shut")).isEmpty();
        assertThat(refusal(HomeLayout.ROWS, "links 5")).startsWith("줄마다 recent");
        assertThat(refusal(HomeLayout.ROWS, "")).isEmpty();
    }

    @Test
    void theMenuBarNamesOnlyBoardsAndSaysHowToWriteAScreen() throws Exception {
        assertThat(refusal(SiteMenu.KEY, "# 이것저것\nplaced_jobs\nlinks\n구인 | /boards/placed_none?page=2"))
                .isEqualTo(noBoard("placed_jobs") + "\n\"links\": 메뉴바에는 \"오늘의 링크 | /links\"처럼 이름과 링크로 쓰세요.\n"
                        + noBoard("placed_none"));
        assertThat(refusal(SiteMenu.KEY, "# placed_jobs\nplaced_job\nplaced_shut\n오늘의 링크 | /links\n구인 | /boards/placed_job/1\n"
                + "바깥 | https://example.com/boards/placed_none")).isEmpty();
    }

    @Test
    void theFootersLinksToBoardsAreLookedAtToo() throws Exception {
        assertThat(refusal(FooterExtras.LINKS, "약관 | /legal/terms\n\n**공지** | /boards/placed_none/2")).isEqualTo(noBoard("placed_none"));
        assertThat(refusal(FooterExtras.TOP, "공지 | /boards/placed_none\n제휴 문의 /boards/placed_jobs")).isEqualTo(noBoard("placed_none"));
        assertThat(refusal(FooterExtras.TOP, "공지 | /boards/placed_job\n제휴 문의 /boards/placed_jobs")).isEmpty();
    }

    /** A board gone since it was written there holds up only the setting that names it. */
    @Test
    void aNameGoneSinceDoesNotHoldUpAnotherSetting() throws Exception {
        siteSettings().put(HomeLayout.ROWS, "recent\nplaced_gone");
        assertThat(refusal(SiteMenu.KEY, "placed_job")).isEmpty();
    }
}
