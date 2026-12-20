package com.javaboard.service.message;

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
import java.util.List;
import java.util.Optional;

/**
 * How many messages a member may send in 24 hours ({@value #DAILY_LIMIT_KEY}; a message to several members counts
 * once per receiver), so an account cannot be used to flood members, and how many messages a box page lists
 * ({@value #PAGE_SIZE_KEY}; the message window is smaller than a board page), and the notice under the message form
 * ({@value #NOTICE_KEY}: messages are stored as written, so members should not put sensitive details in them; web and
 * app, blank hides it). Edited on the site settings screen.
 */
@Component
public class MessageSettings implements SiteSettingDefinitions {

    public static final String DAILY_LIMIT_KEY = "message.daily_send_limit";
    static final int DEFAULT_DAILY_LIMIT = 100;
    static final int MIN_DAILY_LIMIT = 1;
    static final int MAX_DAILY_LIMIT = 10_000;
    public static final String PAGE_SIZE_KEY = "message.page_size";
    static final int DEFAULT_PAGE_SIZE = 10;
    static final int MIN_PAGE_SIZE = 5;
    static final int MAX_PAGE_SIZE = 50;
    public static final String NOTICE_KEY = "message.compose_notice";
    public static final String DEFAULT_NOTICE =
            "쪽지 내용은 암호화되어 저장되지 않습니다. 주민등록번호·계좌·비밀번호 같은 민감한 정보는 쓰지 마세요.";

    private final CachedSetting<Integer> dailyLimit;
    private final CachedSetting<Integer> pageSize;
    private final CachedSetting<String> notice;

    public MessageSettings(SiteSettingRepository repository,
                           @Value("${javaboard.message.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.dailyLimit = new CachedSetting<>(repository, DAILY_LIMIT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_DAILY_LIMIT, MAX_DAILY_LIMIT,
                        DEFAULT_DAILY_LIMIT)), DEFAULT_DAILY_LIMIT, cacheTtl);
        this.pageSize = new CachedSetting<>(repository, PAGE_SIZE_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_PAGE_SIZE, MAX_PAGE_SIZE,
                        DEFAULT_PAGE_SIZE)), DEFAULT_PAGE_SIZE, cacheTtl);
        // Unlike most texts, a saved blank value is kept: it is how an administrator hides the notice.
        this.notice = new CachedSetting<>(repository, NOTICE_KEY,
                value -> Optional.of(value == null ? "" : value.strip()), DEFAULT_NOTICE, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(DAILY_LIMIT_KEY, DEFAULT_DAILY_LIMIT, MIN_DAILY_LIMIT, MAX_DAILY_LIMIT,
                "회원 한 명이 24시간 동안 보낼 수 있는 쪽지 수(받는 사람마다 1통, " + MIN_DAILY_LIMIT + "~" + MAX_DAILY_LIMIT + ")",
                "쪽지 하루 발송 한도는 " + MIN_DAILY_LIMIT + "~" + MAX_DAILY_LIMIT + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(PAGE_SIZE_KEY, DEFAULT_PAGE_SIZE, MIN_PAGE_SIZE, MAX_PAGE_SIZE,
                        "쪽지함 한 페이지에 보이는 쪽지 수(" + MIN_PAGE_SIZE + "~" + MAX_PAGE_SIZE + ")",
                        "쪽지함 목록 수는 " + MIN_PAGE_SIZE + "~" + MAX_PAGE_SIZE + " 사이의 정수여야 합니다."),
                SiteSettingDefinition.text(NOTICE_KEY, DEFAULT_NOTICE,
                        "쪽지 쓰기 창(웹·앱)의 보내기 버튼 아래 안내 문구(비우면 숨김)"));
    }

    @Transactional(readOnly = true)
    public int dailyLimit() {
        return dailyLimit.get();
    }

    @Transactional(readOnly = true)
    public int pageSize() {
        return pageSize.get();
    }

    /** The notice under the message form; blank when the administrator emptied it. */
    @Transactional(readOnly = true)
    public String composeNotice() {
        return notice.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (DAILY_LIMIT_KEY.equals(event.key())) {
            dailyLimit.evict();
        }
        if (PAGE_SIZE_KEY.equals(event.key())) {
            pageSize.evict();
        }
        if (NOTICE_KEY.equals(event.key())) {
            notice.evict();
        }
    }
}
