package com.javaboard.service.minigame.commentbot;

import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The comment bot's settings (admin menu 미니 게임; group 출석·미니 게임 on the site settings screen): on/off (off by default), the member account it writes as, its chance
 * per new post, the smallest and largest points it gives, how many times a member may get them a day, the boards it
 * visits and its words ({@code {points}} becomes the points).
 */
@Component
public class CommentBotSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.comment_bot.enabled";
    public static final String MEMBER_KEY = "minigame.comment_bot.member";
    public static final String PERCENT_KEY = "minigame.comment_bot.percent";
    public static final String MIN_POINTS_KEY = "minigame.comment_bot.min_points";
    public static final String MAX_POINTS_KEY = "minigame.comment_bot.max_points";
    public static final String DAILY_KEY = "minigame.comment_bot.daily";
    public static final String BOARDS_KEY = "minigame.comment_bot.boards";
    public static final String MESSAGE_KEY = "minigame.comment_bot.message";

    public static final String POINTS = "{points}";
    public static final String DEFAULT_MESSAGE = "축하합니다! 행운의 댓글 봇이 " + POINTS + " 포인트를 드려요.";
    public static final int MAX_POINTS = 1_000_000;
    public static final int MAX_DAILY = 1000;

    private static final SiteSettingDefinition ENABLED =
            SiteSettingDefinition.bool(ENABLED_KEY, false, "댓글 봇 사용 (포인트가 켜져 있고 봇 회원 아이디가 있어야 함)");
    private static final SiteSettingDefinition MEMBER = SiteSettingDefinition.text(MEMBER_KEY, "",
            "댓글 봇 회원 아이디 (봇으로 쓸 회원을 만들고 그 아이디, 닉네임이 댓글에 보임)");
    private static final NumberSetting PERCENT = new NumberSetting(PERCENT_KEY, 10, 0, 100);
    private static final NumberSetting MIN_POINTS = new NumberSetting(MIN_POINTS_KEY, 10, 1, MAX_POINTS);
    private static final NumberSetting MAX_POINTS_SETTING = new NumberSetting(MAX_POINTS_KEY, 100, 1, MAX_POINTS);
    private static final NumberSetting DAILY = new NumberSetting(DAILY_KEY, 1, 1, MAX_DAILY);
    private static final SiteSettingDefinition BOARDS =
            SiteSettingDefinition.text(BOARDS_KEY, "", "댓글 봇 게시판 코드 (쉼표로 나눔, 비우면 모든 게시판)");
    private static final SiteSettingDefinition MESSAGE =
            SiteSettingDefinition.text(MESSAGE_KEY, DEFAULT_MESSAGE, "댓글 봇 축하 문구 (" + POINTS + " 자리에 포인트)");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<String> member;
    private final CachedSetting<Integer> percent;
    private final CachedSetting<Integer> minPoints;
    private final CachedSetting<Integer> maxPoints;
    private final CachedSetting<Integer> daily;
    private final CachedSetting<String> boards;
    private final CachedSetting<String> message;

    public CommentBotSettings(SettingCache cache, @Value("${javaboard.minigame.cache-ttl:30s}") Duration ttl) {
        this.enabled = cache.flag(ENABLED, ttl);
        this.member = cache.text(MEMBER, ttl);
        this.percent = cache.number(PERCENT, ttl);
        this.minPoints = cache.number(MIN_POINTS, ttl);
        this.maxPoints = cache.number(MAX_POINTS_SETTING, ttl);
        this.daily = cache.number(DAILY, ttl);
        this.boards = cache.text(BOARDS, ttl);
        this.message = cache.text(MESSAGE, ttl);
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
        return "회원이 새 글을 쓰면 정한 확률로 봇 회원이 축하 댓글을 달고 포인트를 줍니다. 포인트가 켜져 있고 봇 회원 아이디가 있어야 합니다.";
    }

    @Override
    public int gameOrder() {
        return 20;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                MEMBER,
                PERCENT.definition("댓글 봇 확률 (새 글마다, %)", "확률은 0~100 사이의 정수여야 합니다."),
                MIN_POINTS.definition("댓글 봇 최소 포인트", invalidPoints()),
                MAX_POINTS_SETTING.definition("댓글 봇 최대 포인트", invalidPoints()),
                DAILY.definition("댓글 봇 하루 당첨 횟수 (회원마다)", "횟수는 1~" + MAX_DAILY + " 사이의 정수여야 합니다."),
                BOARDS,
                MESSAGE);
    }

    private static String invalidPoints() {
        return "포인트는 1~" + MAX_POINTS + " 사이의 정수여야 합니다.";
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** The bot's member account name (아이디); empty while none is set. */
    public String member() {
        return member.get();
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
