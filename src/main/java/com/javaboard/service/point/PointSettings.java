package com.javaboard.service.point;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The point system's site settings: whether it is on ({@value #ENABLED_KEY}, on by default; off, nothing is earned, charged or
 * refused), the points for signing in (once a day) and for sending a message (up to a daily number of messages), and
 * how many days earned points stay valid (0 = forever; applies to points earned after a change), and after how many days
 * a post's comments no longer earn points (0 = always earn).
 */
@Component
public class PointSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "point.enabled";
    public static final String LOGIN_KEY = "point.login";
    public static final String MESSAGE_KEY = "point.message_send";
    public static final String MESSAGE_DAILY_LIMIT_KEY = "point.message_daily_limit";
    public static final String EXPIRE_DAYS_KEY = "point.expire_days";
    public static final String COMMENT_ARTICLE_DAYS_KEY = "point.comment_article_days";
    static final int DEFAULT_COMMENT_ARTICLE_DAYS = 90;
    static final int MAX_POINTS = 100_000;
    static final int MAX_DAILY_LIMIT = 1_000;
    static final int MAX_EXPIRE_DAYS = 3_650;
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, true,
            "포인트 시스템 사용 여부 (끄면 포인트를 주지도 빼지도 않고, 출석체크·미니 게임·포인트 선물도 못 함)");

    private static final NumberSetting LOGIN = new NumberSetting(LOGIN_KEY, 10, -MAX_POINTS, MAX_POINTS);
    private static final NumberSetting MESSAGE = new NumberSetting(MESSAGE_KEY, 1, -MAX_POINTS, MAX_POINTS);
    private static final NumberSetting MESSAGE_DAILY_LIMIT = new NumberSetting(MESSAGE_DAILY_LIMIT_KEY, 10, 0, MAX_DAILY_LIMIT);
    private static final NumberSetting EXPIRE_DAYS = new NumberSetting(EXPIRE_DAYS_KEY, 0, 0, MAX_EXPIRE_DAYS);
    private static final NumberSetting COMMENT_ARTICLE_DAYS = new NumberSetting(COMMENT_ARTICLE_DAYS_KEY,
            DEFAULT_COMMENT_ARTICLE_DAYS, 0, MAX_EXPIRE_DAYS);

    private final CachedSetting<Boolean> enabled;
    private final Map<String, CachedSetting<Integer>> numbers;

    public PointSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.numbers = Map.of(
                LOGIN_KEY, cache.number(LOGIN),
                MESSAGE_KEY, cache.number(MESSAGE),
                MESSAGE_DAILY_LIMIT_KEY, cache.number(MESSAGE_DAILY_LIMIT),
                EXPIRE_DAYS_KEY, cache.number(EXPIRE_DAYS),
                COMMENT_ARTICLE_DAYS_KEY, cache.number(COMMENT_ARTICLE_DAYS));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POINT;
    }

    /** The switch of the whole point system comes first; the group's other settings follow in key order. */
    @Override
    public List<String> startingOrder() {
        return List.of(ENABLED_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                LOGIN.definition("로그인 포인트(하루 한 번, 음수면 그만큼 뺌)",
                        "로그인 포인트는 " + -MAX_POINTS + "~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                MESSAGE.definition("쪽지 보내기 포인트(받는 사람마다, 음수면 그만큼 내고 모자라면 못 보냄)",
                        "쪽지 보내기 포인트는 " + -MAX_POINTS + "~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                MESSAGE_DAILY_LIMIT.definition(
                        "쪽지 보내기 포인트를 주는 하루 쪽지 수(넘으면 쪽지는 가고 포인트만 없음, 0~" + MAX_DAILY_LIMIT + ")",
                        "쪽지 포인트 하루 한도는 0~" + MAX_DAILY_LIMIT + " 사이의 정수여야 합니다."),
                EXPIRE_DAYS.definition(
                        "포인트 유효기간(일, 0이면 무기한). 바꾼 뒤에 받는 포인트부터 적용",
                        "포인트 유효기간은 0~" + MAX_EXPIRE_DAYS + " 사이의 정수여야 합니다."),
                COMMENT_ARTICLE_DAYS.definition(
                        "이 일수보다 오래된 글에 단 댓글은 포인트를 주지 않음(일, 0이면 제한 없음, 댓글 쓰기에 포인트를 내는 게시판은 그대로 냄)",
                        "오래된 글 댓글 포인트 기준은 0~" + MAX_EXPIRE_DAYS + " 사이의 정수여야 합니다."));
    }

    @Transactional(readOnly = true)
    public boolean enabled() {
        return enabled.get();
    }

    @Transactional(readOnly = true)
    public int login() {
        return numbers.get(LOGIN_KEY).get();
    }

    @Transactional(readOnly = true)
    public int messageSend() {
        return numbers.get(MESSAGE_KEY).get();
    }

    @Transactional(readOnly = true)
    public int messageDailyLimit() {
        return numbers.get(MESSAGE_DAILY_LIMIT_KEY).get();
    }

    @Transactional(readOnly = true)
    public int expireDays() {
        return numbers.get(EXPIRE_DAYS_KEY).get();
    }

    /** Days after which a post's comments earn no points (0 = no limit); a charge for commenting still applies. */
    @Transactional(readOnly = true)
    public int commentArticleDays() {
        return numbers.get(COMMENT_ARTICLE_DAYS_KEY).get();
    }

    /** Whether a comment written now on a post written at {@code articleCreatedAt} is too late to earn points. */
    public boolean tooOldToEarnByComment(Instant articleCreatedAt) {
        int days = commentArticleDays();
        return days > 0 && articleCreatedAt != null
                && articleCreatedAt.isBefore(Instant.now().minus(Duration.ofDays(days)));
    }
}
