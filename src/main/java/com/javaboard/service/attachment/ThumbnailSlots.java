package com.javaboard.service.attachment;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.StatusGauge;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * How many smaller copies of pictures (attachments, web editor images) this server makes at once: site setting
 * {@value #KEY} (0, the default, means the number of CPUs). An upload past the limit waits up to
 * {@code javaboard.attachment.thumbnail-wait} (5s) for a free slot, and is otherwise saved without a smaller copy
 * (shown as uploaded until {@link ThumbnailQueue} makes the copy), so many large photos at once cannot use up the
 * server's memory and CPUs.
 */
@Component
public class ThumbnailSlots implements SiteSettingDefinitions, StatusGauge {

    public static final String KEY = "attachment.thumbnail_concurrency";
    static final int DEFAULT = 0;
    static final int MAX = 64;

    private record Slots(int limit, Semaphore semaphore) {
    }

    private final CachedSetting<Integer> setting;
    private final Duration wait;
    private volatile Slots slots = new Slots(0, new Semaphore(0));

    public ThumbnailSlots(SiteSettingRepository settings,
                          @Value("${javaboard.attachment.settings-cache-ttl:60s}") Duration settingsCacheTtl,
                          @Value("${javaboard.attachment.thumbnail-wait:5s}") Duration wait) {
        this.setting = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
        this.wait = wait;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ATTACHMENT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "이미지 작은 사본(썸네일)을 동시에 몇 개까지 만들지 (0이면 CPU 수, 0~64)",
                "썸네일 동시 생성 수는 0~64 사이의 정수로 입력하세요."));
    }

    @Override
    public List<Reading> readings() {
        var current = slots;
        int limit = limit();
        int inUse = current.limit() - current.semaphore().availablePermits();
        int waiting = current.semaphore().getQueueLength();
        return List.of(new Reading("썸네일 만들기", Math.max(inUse, 0) + " / " + limit + " 작업 중, 대기 " + waiting,
                "한도는 " + KEY + " 설정", waiting > 0));
    }

    /** The current limit: the setting, or the number of CPUs when it is 0. */
    public int limit() {
        int value = setting.get();
        return value > 0 ? value : Math.max(1, Runtime.getRuntime().availableProcessors());
    }

    /** Runs {@code work} in a free slot; empty when it gave nothing or no slot freed within the wait. */
    public <T> Optional<T> run(Supplier<T> work) {
        var current = current();
        try {
            if (!current.semaphore().tryAcquire(wait.toMillis(), TimeUnit.MILLISECONDS)) {
                return Optional.empty();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(work.get());
        } finally {
            current.semaphore().release();
        }
    }

    /**
     * Runs {@code work} only if a slot is free right now (for work that can wait, such as {@link ThumbnailQueue});
     * {@code ran} is false when none was, and the work did not run.
     */
    public <T> Attempt<T> tryRun(Supplier<T> work) {
        var current = current();
        if (!current.semaphore().tryAcquire()) {
            return new Attempt<>(false, null);
        }
        try {
            return new Attempt<>(true, work.get());
        } finally {
            current.semaphore().release();
        }
    }

    /** What {@link #tryRun} did: whether a slot was free, and what the work gave (null for nothing). */
    public record Attempt<T>(boolean ran, T value) {
    }

    /** The slots for the current limit; a changed limit starts new slots (work running in the old ones finishes). */
    private Slots current() {
        int limit = limit();
        var current = slots;
        if (current.limit() != limit) {
            synchronized (this) {
                current = slots;
                if (current.limit() != limit) {
                    current = new Slots(limit, new Semaphore(limit));
                    slots = current;
                }
            }
        }
        return current;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            setting.evict();
        }
    }
}
