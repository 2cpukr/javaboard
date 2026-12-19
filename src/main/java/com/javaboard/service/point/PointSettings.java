package com.javaboard.service.point;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The point system's site settings: whether it is on ({@value #ENABLED_KEY}; off, nothing is earned, charged or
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

    private final CachedSetting<Boolean> enabled;
    private final Map<String, CachedSetting<Integer>> numbers;

    public PointSettings(SiteSettingRepository repository,
                         @Value("${javaboard.point.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.enabled = new CachedSetting<>(repository, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                false, cacheTtl);
        this.numbers = Map.of(
                LOGIN_KEY, number(repository, LOGIN_KEY, -MAX_POINTS, MAX_POINTS, 10, cacheTtl),
                MESSAGE_KEY, number(repository, MESSAGE_KEY, -MAX_POINTS, MAX_POINTS, 1, cacheTtl),
                MESSAGE_DAILY_LIMIT_KEY, number(repository, MESSAGE_DAILY_LIMIT_KEY, 0, MAX_DAILY_LIMIT, 10, cacheTtl),
                EXPIRE_DAYS_KEY, number(repository, EXPIRE_DAYS_KEY, 0, MAX_EXPIRE_DAYS, 0, cacheTtl),
                COMMENT_ARTICLE_DAYS_KEY, number(repository, COMMENT_ARTICLE_DAYS_KEY, 0, MAX_EXPIRE_DAYS,
                        DEFAULT_COMMENT_ARTICLE_DAYS, cacheTtl));
    }

    private static CachedSetting<Integer> number(SiteSettingRepository repository, String key, int min, int max,
                                                 int fallback, Duration ttl) {
        return new CachedSetting<>(repository, key,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, min, max, fallback)), fallback, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POINT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(ENABLED_KEY, false, "포인트 시스템 사용 여부"),
                SiteSettingDefinition.number(LOGIN_KEY, 10, -MAX_POINTS, MAX_POINTS, "로그인 포인트(하루 한 번)",
                        "로그인 포인트는 " + -MAX_POINTS + "~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(MESSAGE_KEY, 1, -MAX_POINTS, MAX_POINTS, "쪽지 보내기 포인트(받는 사람마다)",
                        "쪽지 보내기 포인트는 " + -MAX_POINTS + "~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(MESSAGE_DAILY_LIMIT_KEY, 10, 0, MAX_DAILY_LIMIT,
                        "쪽지 포인트를 받는 하루 쪽지 수(0~" + MAX_DAILY_LIMIT + ")",
                        "쪽지 포인트 하루 한도는 0~" + MAX_DAILY_LIMIT + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(EXPIRE_DAYS_KEY, 0, 0, MAX_EXPIRE_DAYS,
                        "포인트 유효기간(일, 0이면 무기한)",
                        "포인트 유효기간은 0~" + MAX_EXPIRE_DAYS + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(COMMENT_ARTICLE_DAYS_KEY, DEFAULT_COMMENT_ARTICLE_DAYS, 0, MAX_EXPIRE_DAYS,
                        "이 일수보다 오래된 글에 단 댓글은 포인트를 주지 않음(일, 0이면 제한 없음)",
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (ENABLED_KEY.equals(event.key())) {
            enabled.evict();
        }
        var number = numbers.get(event.key());
        if (number != null) {
            number.evict();
        }
    }
}
