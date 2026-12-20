package com.javaboard.service.message;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * A member keeping messages past the retention period ({@link MessageRetention}): each side keeps its own copy (the
 * kept box, {@code /messages/kept}), up to {@value #LIMIT_KEY} messages (default {@value #DEFAULT_LIMIT}), so keeping
 * cannot quietly turn the period off. Removing a kept message removes it as before.
 */
@Service
public class MessageKeeping implements SiteSettingDefinitions {

    public static final String LIMIT_KEY = "message.keep_limit";
    static final int DEFAULT_LIMIT = 200;
    static final int MIN_LIMIT = 10;
    static final int MAX_LIMIT = 10_000;

    private final MessageRepository messages;
    private final CachedSetting<Integer> limit;

    public MessageKeeping(MessageRepository messages, SiteSettingRepository settings,
                          @Value("${javaboard.message.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.messages = messages;
        this.limit = new CachedSetting<>(settings, LIMIT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_LIMIT, MAX_LIMIT, DEFAULT_LIMIT)),
                DEFAULT_LIMIT, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(LIMIT_KEY, DEFAULT_LIMIT, MIN_LIMIT, MAX_LIMIT,
                "회원 한 명이 보관할 수 있는 쪽지 수(보관한 쪽지는 보관 기간이 지나도 지우지 않음, " + MIN_LIMIT + "~" + MAX_LIMIT + ")",
                "쪽지 보관 한도는 " + MIN_LIMIT + "~" + MAX_LIMIT + " 사이의 정수여야 합니다."));
    }

    /** The most messages a member may keep. */
    @Transactional(readOnly = true)
    public int limit() {
        return limit.get();
    }

    /**
     * Keeps (or stops keeping) the member's messages among {@code ids} that are in their boxes; returns how many were
     * theirs. 409 when keeping them would pass {@link #limit()}.
     */
    @Transactional
    public int keep(Long userId, Collection<Long> ids, boolean keep) {
        if (ids.isEmpty()) {
            return 0;
        }
        var owned = messages.findOwnedBy(userId, ids);
        if (keep) {
            long adding = owned.stream().filter(message -> !message.keptBy(userId)).count();
            int most = limit();
            if (adding > 0 && messages.countKept(userId) + adding > most) {
                throw new BusinessException(HttpStatus.CONFLICT, "쪽지 보관은 " + most + "통까지입니다. 보관함에서 필요 없는 쪽지의 보관을 해제하세요.");
            }
        }
        owned.forEach(message -> message.keepFor(userId, keep));
        return owned.size();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (LIMIT_KEY.equals(event.key())) {
            limit.evict();
        }
    }
}
