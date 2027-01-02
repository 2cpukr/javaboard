package com.javaboard.service.board.home;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.footer.FooterExtras;
import com.javaboard.service.settings.SiteSettingChangeCheck;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Refuses a name that is nothing on this site in the home page's rows, the menu bar and the footer's links, and says
 * which (user decision 2027-01-02): it would leave its place empty without a word. A closed board is still a name. Only
 * a value being saved is asked, so a board deleted later does not hold up the other settings.
 */
@Component
class PlacedNames implements SiteSettingChangeCheck {

    private static final Pattern BOARD_LINK = Pattern.compile("/boards/([^/?#]+).*");
    /** How the menu bar names the screens that the home page's rows name with a word. */
    private static final Map<String, String> SCREENS = Map.of(HomeLayout.RECENT, "최근 게시글 | /recent",
            HomeLayout.POPULAR, "인기글 | /popular", HomeLayout.LINKS, "오늘의 링크 | /links");

    private final HomeLayout layout;
    private final BoardDirectory boards;

    PlacedNames(HomeLayout layout, BoardDirectory boards) {
        this.layout = layout;
        this.boards = boards;
    }

    @Override
    public void check(String key, String value) {
        var wrong = switch (key) {
            case HomeLayout.ROWS -> HomeRow.all(value).stream().flatMap(HomeRow::boxes)
                    .filter(box -> !layout.known(box)).map(PlacedNames::wrong);
            case SiteMenu.KEY -> SiteMenu.lines(value).stream().filter(line -> !line.startsWith("#"))
                    .flatMap(line -> (line.contains("|") ? link(line) : entry(line)).stream());
            case FooterExtras.LINKS, FooterExtras.TOP -> SiteMenu.lines(value).stream().filter(line -> line.contains("|"))
                    .flatMap(line -> link(line).stream());
            default -> Stream.<String>empty();
        };
        var message = wrong.distinct().collect(Collectors.joining("\n"));
        if (!message.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
    }

    private static String wrong(HomeLine box) {
        return box.banner() ? "\"banner:" + box.code() + "\": 표시 위치가 \"첫 화면 상자 사이\"인 배너 그룹 중에 없는 코드입니다."
                : noBoard(box.code());
    }

    private Optional<String> entry(String code) {
        if (boards.byCode(code).isPresent()) {
            return Optional.empty();
        }
        var screen = SCREENS.get(code);
        return Optional.of(screen == null ? noBoard(code)
                : "\"" + code + "\": 메뉴바에는 \"" + screen + "\"처럼 이름과 링크로 쓰세요.");
    }

    /** What is wrong with a line {@code name | link} whose link is to a board of this site. */
    private Optional<String> link(String line) {
        var board = BOARD_LINK.matcher(line.substring(line.indexOf('|') + 1).strip());
        return board.matches() && boards.byCode(board.group(1)).isEmpty() ? Optional.of(noBoard(board.group(1))) : Optional.empty();
    }

    private static String noBoard(String code) {
        return "\"" + code + "\": 없는 게시판입니다. 게시판 영문 주소를 확인하세요.";
    }
}
