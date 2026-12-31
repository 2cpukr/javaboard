package com.javaboard.service.app.push;

import com.javaboard.domain.notification.NotificationChannel;
import com.javaboard.domain.app.AppSession;
import com.javaboard.dto.app.AppDestination;
import com.javaboard.dto.app.AppPushView;
import com.javaboard.dto.notification.NotificationPush;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.service.notification.NotificationChannelService;
import com.javaboard.service.notification.NotificationCreatedEvent;
import com.javaboard.service.notification.NotificationGroupService;
import com.javaboard.service.notification.NotificationQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;

/**
 * App push: each app sign-in (device) may register its push token, and every new notification is pushed to the
 * member's devices after it is saved, unless the member switched app push off (the {@code APP_PUSH} notification
 * channel, also on the web's notification settings) or that kind ({@link NotificationGroupService}). Which notifications exist is the web's rule; push only tells
 * about them. A push is queued with the notification ({@link OutboxQueue}) and sent by {@link PushOutboxHandler} after
 * the commit, so a post never waits for it and a push that failed everywhere is tried again.
 */
@Service
public class AppPushService {

    private static final int MAX_TOKEN = 512;
    private static final Logger log = LoggerFactory.getLogger(AppPushService.class);

    private final AppSessionRepository sessions;
    private final NotificationChannelService channels;
    private final NotificationGroupService groups;
    private final NotificationQueryService notifications;
    private final AppPushSender sender;
    private final OutboxQueue outbox;
    private final TransactionTemplate transactions;

    public AppPushService(AppSessionRepository sessions, NotificationChannelService channels, NotificationGroupService groups,
                          NotificationQueryService notifications, AppPushSender sender, OutboxQueue outbox,
                          TransactionTemplate transactions) {
        this.sessions = sessions;
        this.channels = channels;
        this.groups = groups;
        this.notifications = notifications;
        this.sender = sender;
        this.outbox = outbox;
        this.transactions = transactions;
    }

    /** This device's push token (a token another sign-in held moves here: the device signed in again). */
    @Transactional
    public void register(Long sessionId, String token) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN || !token.strip().matches("[\\x21-\\x7E]+")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "푸시 토큰이 올바르지 않습니다.");
        }
        sessions.clearPushToken(token.strip());
        sessions.findById(sessionId).orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."))
                .changePushToken(token.strip());
    }

    @Transactional(readOnly = true)
    public AppPushView status(Long userId, Long sessionId) {
        return new AppPushView(channels.isOn(userId, NotificationChannel.APP_PUSH),
                sessions.findById(sessionId).map(session -> session.getPushToken() != null).orElse(false),
                sender.configured());
    }

    /** The member's choice for all their devices (and the web's notification settings). */
    @Transactional
    public void enable(Long userId, boolean enabled) {
        channels.set(userId, NotificationChannel.APP_PUSH, enabled);
    }

    /**
     * Queues the push with the notification (sent once it is committed); a member without a device, or who switched
     * this kind off, has nothing to queue.
     */
    @EventListener
    public void onNotificationCreated(NotificationCreatedEvent event) {
        if (sender.configured() && sessions.existsByUserIdAndPushTokenIsNotNull(event.userId())
                && groups.announces(event.userId(), event.type())) {
            outbox.add(PushOutboxHandler.KIND, event.notificationId() + ":" + event.userId());
        }
    }

    /** A message and the devices it goes to. */
    private record Delivery(NotificationPush message, List<String> tokens) {
    }

    /**
     * Pushes a notification to the member's devices now; false when no device got it and one failed (try again
     * later; a device that is gone is forgotten), true when sent or when there is nothing to send (push off, no device,
     * the notification gone).
     */
    boolean push(Long notificationId, Long userId) {
        var work = transactions.execute(status -> {
            if (!channels.isOn(userId, NotificationChannel.APP_PUSH)) {
                return null;
            }
            var message = notifications.push(notificationId).orElse(null);
            var tokens = sessions.findByUserIdAndPushTokenIsNotNull(userId).stream()
                    .map(AppSession::getPushToken).distinct().toList();
            return message == null || tokens.isEmpty() ? null : new Delivery(message, tokens);
        });
        if (work == null) {
            return true;
        }
        var message = work.message();
        var tokens = work.tokens();
        var destination = AppDestination.of(message.link());
        var data = new LinkedHashMap<String, String>();
        data.put("notificationId", String.valueOf(message.notificationId()));
        data.put("kind", destination.kind());
        data.put("link", destination.link());
        data.put("boardCode", destination.boardCode());
        data.put("articleId", destination.articleId() == null ? null : String.valueOf(destination.articleId()));
        data.put("commentId", destination.commentId() == null ? null : String.valueOf(destination.commentId()));
        data.put("messageId", destination.messageId() == null ? null : String.valueOf(destination.messageId()));
        boolean sent = false;
        boolean failed = false;
        for (var token : tokens) {
            var result = sender.send(token, message.title(), message.text(), data);
            if (result == AppPushSender.Result.GONE) {
                transactions.executeWithoutResult(status -> sessions.clearPushToken(token));
            }
            sent |= result == AppPushSender.Result.SENT;
            failed |= result == AppPushSender.Result.FAILED;
        }
        // Once one device has it, the others are not tried again: that one would get it twice.
        boolean again = failed && !sent;
        if (again) {
            log.info("Pushing notification {} reached no device", notificationId);
        }
        return !again;
    }
}
