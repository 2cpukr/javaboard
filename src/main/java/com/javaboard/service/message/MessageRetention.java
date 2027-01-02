package com.javaboard.service.message;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.message.Message;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.PeriodText;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.settings.StoredSettings;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * How long messages stay ({@value #KEY}, months, default {@value #DEFAULT_MONTHS}; review 04 S08: kept for ever they
 * would pile up what members once wrote each other), and the nightly job that takes older ones out of each side's box
 * unless that side kept it ({@link MessageKeeping}); a message neither side has any more is deleted. Lost unread
 * messages leave the receiver's unread count. Runs in batches of {@value #BATCH}, each in its own transaction.
 */
@Component
public class MessageRetention implements SiteSettingDefinitions {

    public static final String KEY = "message.retention_months";
    static final int DEFAULT_MONTHS = 24;
    static final int MIN_MONTHS = 1;
    static final int MAX_MONTHS = 120;
    static final int BATCH = 500;
    private static final NumberSetting MONTHS = new NumberSetting(KEY, DEFAULT_MONTHS, MIN_MONTHS, MAX_MONTHS);
    private static final String RANGE = PeriodText.months(MIN_MONTHS, MAX_MONTHS);

    private final MessageRepository messages;
    private final StoredSettings settings;
    private final UnreadCounters counters;
    private final StorageTimeZone storageTimeZone;
    private final NewTransaction transaction;
    private final ApplicationEventPublisher events;
    private final MessagePhotos photos;

    public MessageRetention(MessageRepository messages, StoredSettings settings, UnreadCounters counters,
                            StorageTimeZone storageTimeZone, NewTransaction transaction,
                            ApplicationEventPublisher events, MessagePhotos photos) {
        this.photos = photos;
        this.events = events;
        this.messages = messages;
        this.settings = settings;
        this.counters = counters;
        this.storageTimeZone = storageTimeZone;
        this.transaction = transaction;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    /** What is deleted does not come back. */
    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(MONTHS.months(
                "쪽지 보관 기간(" + RANGE + ", 기본 " + PeriodText.months(DEFAULT_MONTHS)
                        + "): 지나면 쪽지함에서 지움, 회원이 보관한 쪽지는 남김",
                "쪽지 보관 기간은 " + RANGE + " 사이의 정수여야 합니다."));
    }

    /** The period in months. */
    @Transactional(readOnly = true)
    public int months() {
        return settings.number(MONTHS);
    }

    /** The period as members read it: "2년", "18개월". */
    public String period() {
        return PeriodText.months(months());
    }

    @JobLabel("보관 기간 지난 쪽지 지우기")
    @Scheduled(cron = "${javaboard.message.retention-cron:0 10 5 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void run() {
        removeBefore(LocalDate.now(storageTimeZone.zone()).minusMonths(months()).atStartOfDay(storageTimeZone.zone()).toInstant());
    }

    /** Takes the messages sent before {@code before} out of the boxes that did not keep them; returns how many. */
    public int removeBefore(Instant before) {
        int total = 0;
        while (true) {
            int done = transaction.get(() -> batch(before));
            total += done;
            if (done < BATCH) {
                return total;
            }
        }
    }

    private int batch(Instant before) {
        var expired = messages.findExpired(before, Limit.of(BATCH));
        events.publishEvent(new MessagesLeftInboxEvent(expired.stream()
                .filter(message -> !message.isReceiverKept() && !message.isReceiverDeleted()).map(Message::getId).toList()));
        var gone = new ArrayList<Long>();
        for (var message : expired) {
            if (message.expire()) {
                counters.add(message.getReceiver().getId(), UnreadKind.MESSAGE, -1);
            }
            if (message.keptByNobody()) {
                messages.delete(message);
                gone.add(message.getPhotoGroupId());
            }
        }
        photos.release(gone);
        return expired.size();
    }
}
