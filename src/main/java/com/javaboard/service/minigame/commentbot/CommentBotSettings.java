package com.javaboard.service.minigame.commentbot;

import com.javaboard.exception.BusinessException;
import com.javaboard.dto.common.NicknameLook;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.NicknameLengthLimit;
import com.javaboard.service.point.policy.PointText;
import org.springframework.http.HttpStatus;
import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The comment bot's settings (admin menu 미니 게임; group 미니 게임 on the site settings screen): on/off (off by default), the name it writes under (no member account), its chance
 * per new post, the smallest and largest points it gives, how many times a member may get them a day, the boards it
 * visits and its words ({@code {points}} becomes the points).
 */
@Component
public class CommentBotSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.comment_bot.enabled";
    public static final String NAME_KEY = "minigame.comment_bot.name";
    public static final String PERCENT_KEY = "minigame.comment_bot.percent";
    public static final String MIN_POINTS_KEY = "minigame.comment_bot.min_points";
    public static final String MAX_POINTS_KEY = "minigame.comment_bot.max_points";
    public static final String DAILY_KEY = "minigame.comment_bot.daily";
    public static final String BOARDS_KEY = "minigame.comment_bot.boards";
    public static final String MESSAGE_KEY = "minigame.comment_bot.message";

    public static final String DEFAULT_NAME = "댓글봇";
    public static final String POINTS = "{points}";
    public static final String DEFAULT_MESSAGE = "축하합니다! 행운의 댓글 봇이 " + POINTS + " 포인트를 드려요.";
    public static final int MAX_POINTS = 1_000_000;
    public static final int MAX_DAILY = 1000;

    private static final SiteSettingDefinition ENABLED =
            SiteSettingDefinition.bool(ENABLED_KEY, false, "댓글 봇 사용 (포인트가 켜져 있어야 함)");
    private static final SiteSettingDefinition NAME = SiteSettingDefinition.text(NAME_KEY, DEFAULT_NAME,
            "댓글 봇 이름 (댓글에 보임, 회원은 이 이름을 닉네임으로 쓸 수 없음)");
    private static final NumberSetting PERCENT = new NumberSetting(PERCENT_KEY, 10, 0, 100);
    private static final NumberSetting MIN_POINTS = new NumberSetting(MIN_POINTS_KEY, 10, 1, MAX_POINTS);
    private static final NumberSetting MAX_POINTS_SETTING = new NumberSetting(MAX_POINTS_KEY, 100, 1, MAX_POINTS);
    private static final NumberSetting DAILY = new NumberSetting(DAILY_KEY, 1, 1, MAX_DAILY);
    private static final SiteSettingDefinition BOARDS =
            SiteSettingDefinition.text(BOARDS_KEY, "", "댓글 봇이 다니는 게시판의 영문 주소 (쉼표로 나눔, 비우면 모든 게시판, Q&A·한줄은 빠짐)");
    private static final SiteSettingDefinition MESSAGE =
            SiteSettingDefinition.text(MESSAGE_KEY, DEFAULT_MESSAGE, "댓글 봇 축하 문구 (" + POINTS + " 자리에 포인트)");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<String> name;
    private final CachedSetting<Integer> percent;
    private final CachedSetting<Integer> minPoints;
    private final CachedSetting<Integer> maxPoints;
    private final CachedSetting<Integer> daily;
    private final CachedSetting<String> boards;
    private final CachedSetting<String> message;

    private final AccountService accounts;
    private final NicknameLengthLimit nameLength;

    public CommentBotSettings(SettingCache cache, AccountService accounts, NicknameLengthLimit nameLength) {
        this.accounts = accounts;
        this.nameLength = nameLength;
        this.enabled = cache.flag(ENABLED);
        this.name = cache.text(NAME);
        this.percent = cache.number(PERCENT);
        this.minPoints = cache.number(MIN_POINTS);
        this.maxPoints = cache.number(MAX_POINTS_SETTING);
        this.daily = cache.number(DAILY);
        this.boards = cache.text(BOARDS);
        this.message = cache.text(MESSAGE);
    }

    @Override
    public String gameKey() {
        return CommentBot.GAME;
    }

    @Override
    public String gameLabel() {
        return "댓글 봇";
    }

    @Override
    public String gameDescription() {
        return "회원이 새 글을 쓰면 정한 확률로 봇이 축하 댓글을 달고 포인트를 줍니다. 봇은 회원 계정 없이 이름만 정하고, 포인트가 켜져 있어야 합니다.";
    }

    /** The bot's name follows the rules of a nickname and is nobody's, so it is not taken for a member. */
    @Override
    public String stored(String key, String typed) {
        if (key.equals(NAME_KEY)) {
            nameProblem(typed).ifPresent(problem -> {
                throw new BusinessException(HttpStatus.BAD_REQUEST, key, problem);
            });
        }
        return typed;
    }

    private Optional<String> nameProblem(String name) {
        if (name.codePointCount(0, name.length()) < NicknameLengthLimit.MIN || !nameLength.fits(name)) {
            return Optional.of("댓글 봇 이름은 " + NicknameLengthLimit.MIN + "~" + nameLength.maxLength() + "자여야 합니다.");
        }
        return NicknameLook.problem(name).or(() -> accounts.nicknameFree(name) ? Optional.empty()
                : Optional.of("회원이 쓰고 있는 닉네임입니다. 다른 이름을 써 주세요."));
    }

    @Override
    public boolean nickname(String key) {
        return key.equals(NAME_KEY);
    }

    @Override
    public int gameOrder() {
        return 20;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                NAME,
                PERCENT.definition("댓글 봇 확률 (새 글마다, %)", "확률은 0~100 사이의 정수여야 합니다."),
                MIN_POINTS.definition("댓글 봇 최소 포인트", invalidPoints()),
                MAX_POINTS_SETTING.definition("댓글 봇 최대 포인트", invalidPoints()),
                DAILY.definition("댓글 봇 하루 당첨 횟수 (회원마다 1~" + MAX_DAILY + ", 0은 안 됨, 제한 없이 주려면 " + MAX_DAILY + ")",
                        "횟수는 1~" + MAX_DAILY + " 사이의 정수여야 합니다. 제한 없이 주려면 " + MAX_DAILY + "을 넣어 주세요."),
                BOARDS,
                MESSAGE);
    }

    private static String invalidPoints() {
        return "포인트는 1~" + MAX_POINTS + " 사이의 정수여야 합니다.";
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** The name its comments show. */
    public String name() {
        return name.get();
    }

    /** How it works, for members: on the point policy page and when its name is pressed. */
    public List<String> rules() {
        var rules = new ArrayList<String>();
        rules.add("사람이 아니라 사이트의 자동 댓글입니다. 답글을 달아도 대답하지 않습니다.");
        rules.add("새 글을 쓰면 " + percent() + "% 확률로 축하 댓글을 달고 " + (minPoints() == maxPoints()
                ? PointText.plain(minPoints()) + "을 드립니다."
                : PointText.plain(minPoints()) + "~" + PointText.plain(maxPoints()) + " 중 무작위로 드립니다."));
        rules.add("회원마다 하루 " + daily() + "번까지 받습니다.");
        if (!boards.get().isBlank()) {
            rules.add("정해진 게시판에만 옵니다.");
        }
        rules.add("자기 글을 지우면 봇이 준 포인트를 회수하고, 그날은 봇이 더 오지 않습니다.");
        return List.copyOf(rules);
    }

    public int percent() {
        return percent.get();
    }

    public int minPoints() {
        return Math.min(minPoints.get(), maxPoints.get());
    }

    public int maxPoints() {
        return Math.max(minPoints.get(), maxPoints.get());
    }

    public int daily() {
        return daily.get();
    }

    /** Whether the bot visits the board: every board when none is named. */
    public boolean visits(String boardCode) {
        Set<String> codes = Arrays.stream(boards.get().split("[,\\s]+"))
                .filter(code -> !code.isEmpty()).collect(Collectors.toSet());
        return codes.isEmpty() || codes.contains(boardCode);
    }

    /** Its comment for these points. */
    public String message(long points) {
        var text = message.get();
        var amount = String.format("%,d", points);
        return text.contains(POINTS) ? text.replace(POINTS, amount) : text + " (+" + amount + ")";
    }
}
