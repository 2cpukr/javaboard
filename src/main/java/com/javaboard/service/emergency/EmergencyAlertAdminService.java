package com.javaboard.service.emergency;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.emergency.EmergencyAlertSend;
import com.javaboard.domain.emergency.TelegramRecipient;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.emergency.TelegramRecipientRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.ScreenSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The 긴급 알림 screen (menu {@value #MENU}, super administrators only): who gets emergency alerts on Telegram and which
 * kinds each one gets ({@link EmergencyAlertKinds}), a test message per recipient, when alerts are sent and the latest
 * sent. Recipient changes are audited by id and kinds (never the chat id); the settings through
 * {@link ScreenSettings}. A test may be sent once every {@value #TEST_GAP_SECONDS} seconds.
 */
@Service
public class EmergencyAlertAdminService {

    public static final String MENU = "emergency-alerts";
    static final String PAGE = "/admin/" + MENU;
    static final int TEST_GAP_SECONDS = 5;
    static final String NOT_FOUND = "받는 사람을 찾을 수 없습니다.";
    static final String DUPLICATE = "이미 등록된 chat id입니다.";
    static final String UNKNOWN_KIND = "없는 알림 종류입니다.";
    static final String TEST_WAIT = "시험 발송은 " + TEST_GAP_SECONDS + "초에 한 번 할 수 있습니다.";
    static final String TEST_TEXT = "긴급 알림 시험 발송입니다. 이 메시지가 보이면 긴급 알림을 받을 수 있습니다.";

    /** One recipient on the screen, with the names of the kinds they get. */
    public record RecipientView(Long id, String name, String chatId, List<String> kinds, List<String> kindLabels) {
        public String kindsText() {
            return String.join(",", kinds);
        }
    }

    /** One alert sent, with its kind's name. */
    public record SendView(String kind, String title, int recipients, int failures, String createdAt) {
    }

    /** Everything the screen shows. */
    public record Overview(List<RecipientView> recipients, List<EmergencyAlertKind> kinds, boolean configured,
                           List<SiteSettingRow.Card> cards, List<SendView> sends) {
    }

    /** How a test message went. */
    public record TestResult(boolean sent, String problem) {
    }

    private final TelegramRecipientRepository recipients;
    private final EmergencyAlertKinds kinds;
    private final EmergencyAlerts alerts;
    private final TelegramSender sender;
    private final ScreenSettings screens;
    private final AuditRecorder auditRecorder;
    private final SuperAdminChangeAlert changeAlert;
    private final DisplayTime displayTime;
    private final AtomicReference<Instant> lastTest = new AtomicReference<>(Instant.EPOCH);

    public EmergencyAlertAdminService(TelegramRecipientRepository recipients, EmergencyAlertKinds kinds,
                                      EmergencyAlerts alerts, TelegramSender sender, ScreenSettings screens,
                                      AuditRecorder auditRecorder,
                                      DisplayTime displayTime, SuperAdminChangeAlert changeAlert) {
        this.changeAlert = changeAlert;
        this.displayTime = displayTime;
        this.recipients = recipients;
        this.kinds = kinds;
        this.alerts = alerts;
        this.sender = sender;
        this.screens = screens;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        var list = recipients.findAllByOrderByIdAsc().stream().map(this::view).toList();
        var sends = alerts.recent().stream().map(this::view).toList();
        return new Overview(list, kinds.all(), sender.configured(), screens.cards(PAGE), sends);
    }

    @Transactional
    public RecipientView create(TelegramRecipientRequest request) {
        var chatId = request.chatId().strip();
        if (recipients.existsByChatId(chatId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "chatId", DUPLICATE);
        }
        var kindIds = kindIds(request.kinds());
        var saved = recipients.save(new TelegramRecipient(request.name().strip(), chatId, kindIds));
        auditRecorder.recordAdminAction(AuditAction.TELEGRAM_RECIPIENT_CREATE, String.valueOf(saved.getId()),
                "kinds=" + String.join(",", kindIds));
        changeAlert.changed("긴급 알림 받는 사람 더함: " + saved.getName());
        return view(saved);
    }

    @Transactional
    public RecipientView update(Long id, TelegramRecipientRequest request) {
        var recipient = find(id);
        var chatId = request.chatId().strip();
        if (recipients.existsByChatIdAndIdNot(chatId, id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "chatId", DUPLICATE);
        }
        var kindIds = kindIds(request.kinds());
        var before = view(recipient);
        recipient.change(request.name().strip(), chatId, kindIds);
        auditRecorder.recordAdminAction(AuditAction.TELEGRAM_RECIPIENT_UPDATE, String.valueOf(id),
                "kinds=" + String.join(",", kindIds));
        var after = view(recipient);
        if (!after.equals(before)) {
            changeAlert.changed("긴급 알림 받는 사람 고침: " + before.name()
                    + (after.name().equals(before.name()) ? "" : " → " + after.name())
                    + (after.chatId().equals(before.chatId()) ? "" : ", 받는 텔레그램(chat id) 바뀜")
                    + (after.kinds().equals(before.kinds()) ? "" : ", 받을 알림: " + (after.kinds().isEmpty() ? "없음" : String.join(", ", after.kindLabels()))));
        }
        return after;
    }

    @Transactional
    public void delete(Long id) {
        var recipient = find(id);
        recipients.delete(recipient);
        changeAlert.changed("긴급 알림 받는 사람 지움: " + recipient.getName());
        auditRecorder.recordAdminAction(AuditAction.TELEGRAM_RECIPIENT_DELETE, String.valueOf(id));
    }

    /** Sends a test message to one recipient and waits for Telegram's answer. */
    @Transactional
    public TestResult test(Long id) {
        var recipient = find(id);
        var now = Instant.now();
        var last = lastTest.get();
        if (last.plusSeconds(TEST_GAP_SECONDS).isAfter(now) || !lastTest.compareAndSet(last, now)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, TEST_WAIT);
        }
        var result = sender.send(recipient.getChatId(), alerts.text("시험 발송", TEST_TEXT));
        auditRecorder.recordAdminAction(AuditAction.TELEGRAM_TEST, String.valueOf(id), "sent=" + result.sent());
        return new TestResult(result.sent(), result.problem());
    }

    /** Saves what tells of trouble: the 스로틀링 급증 conditions and the limits of the operations watches. */
    @Transactional
    public void updateSettings(Map<String, String> values) {
        screens.save(PAGE, values);
    }

    private TelegramRecipient find(Long id) {
        return recipients.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    private List<String> kindIds(List<String> requested) {
        var ids = new LinkedHashSet<String>();
        for (var id : requested) {
            if (!kinds.exists(id)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "kinds", UNKNOWN_KIND);
            }
            ids.add(id);
        }
        return kinds.all().stream().map(EmergencyAlertKind::id).filter(ids::contains).toList();
    }

    private String label(String id) {
        return kinds.all().stream().filter(kind -> kind.id().equals(id)).map(EmergencyAlertKind::label).findFirst().orElse(id);
    }

    private RecipientView view(TelegramRecipient recipient) {
        var ids = recipient.kinds();
        return new RecipientView(recipient.getId(), recipient.getName(), recipient.getChatId(), ids,
                ids.stream().map(this::label).toList());
    }

    private SendView view(EmergencyAlertSend send) {
        return new SendView(label(send.getKind()), send.getTitle(), send.getRecipients(), send.getFailures(),
                displayTime.format(send.getCreatedAt()));
    }
}
