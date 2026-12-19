package com.javaboard.service.minigame.commentbot;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.CachedSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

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

    private final CachedSettings cache;
    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<String> member;
    private final CachedSetting<Integer> percent;
    private final CachedSetting<Integer> minPoints;
    private final CachedSetting<Integer> maxPoints;
    private final CachedSetting<Integer> daily;
    private final CachedSetting<String> boards;
    private final CachedSetting<String> message;

    public CommentBotSettings(SiteSettingRepository repository, @Value("${javaboard.minigame.cache-ttl:30s}") Duration ttl) {
        this.cache = new CachedSettings(repository, ttl);
        this.enabled = cache.flag(ENABLED_KEY, false);
        this.member = cache.text(MEMBER_KEY, "");
        this.percent = cache.number(PERCENT_KEY, 0, 100, 10);
        this.minPoints = cache.number(MIN_POINTS_KEY, 1, MAX_POINTS, 10);
        this.maxPoints = cache.number(MAX_POINTS_KEY, 1, MAX_POINTS, 100);
        this.daily = cache.number(DAILY_KEY, 1, MAX_DAILY, 1);
        this.boards = cache.text(BOARDS_KEY, "");
        this.message = cache.text(MESSAGE_KEY, DEFAULT_MESSAGE);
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
                SiteSettingDefinition.bool(ENABLED_KEY, false, "댓글 봇 사용 (포인트가 켜져 있고 봇 회원 아이디가 있어야 함)"),
                SiteSettingDefinition.text(MEMBER_KEY, "", "댓글 봇 회원 아이디 (봇으로 쓸 회원을 만들고 그 아이디, 닉네임이 댓글에 보임)"),
                SiteSettingDefinition.number(PERCENT_KEY, 10, 0, 100, "댓글 봇 확률 (새 글마다, %)",
                        "확률은 0~100 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(MIN_POINTS_KEY, 10, 1, MAX_POINTS, "댓글 봇 최소 포인트", invalidPoints()),
                SiteSettingDefinition.number(MAX_POINTS_KEY, 100, 1, MAX_POINTS, "댓글 봇 최대 포인트", invalidPoints()),
                SiteSettingDefinition.number(DAILY_KEY, 1, 1, MAX_DAILY, "댓글 봇 하루 당첨 횟수 (회원마다)",
                        "횟수는 1~" + MAX_DAILY + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.text(BOARDS_KEY, "", "댓글 봇 게시판 코드 (쉼표로 나눔, 비우면 모든 게시판)"),
                SiteSettingDefinition.text(MESSAGE_KEY, DEFAULT_MESSAGE, "댓글 봇 축하 문구 (" + POINTS + " 자리에 포인트)"));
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        cache.evict(event.key());
    }
}
