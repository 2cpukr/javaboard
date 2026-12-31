package com.javaboard.service.app.push;

import com.javaboard.domain.app.AppSession;
import com.javaboard.domain.notification.NotificationChannel;
import com.javaboard.dto.notification.NotificationPush;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.service.app.push.AppPushSender.Result;
import com.javaboard.service.notification.NotificationChannelService;
import com.javaboard.service.notification.NotificationGroupService;
import com.javaboard.service.notification.NotificationQueryService;
import com.javaboard.service.outbox.OutboxQueue;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** When a member's devices answer differently: tried again only while none has it and one may still get it. */
class AppPushRetryTest {

    @ParameterizedTest
    @CsvSource({"SENT SENT,true", "SENT FAILED,true", "FAILED SENT,true", "SENT GONE,true", "GONE GONE,true",
            "FAILED FAILED,false", "GONE FAILED,false", "FAILED GONE,false"})
    void aGoneDeviceDoesNotCountAsReached(String answers, boolean done) {
        var results = List.of(answers.split(" ")).stream().map(Result::valueOf).toList();
        var sessions = mock(AppSessionRepository.class);
        var channels = mock(NotificationChannelService.class);
        var notifications = mock(NotificationQueryService.class);
        var sender = mock(AppPushSender.class);
        var message = mock(NotificationPush.class);
        when(message.link()).thenReturn("/boards/free/1");
        when(message.notificationId()).thenReturn(1L);
        when(channels.isOn(2L, NotificationChannel.APP_PUSH)).thenReturn(true);
        when(notifications.push(1L)).thenReturn(Optional.of(message));
        var devices = IntStream.range(0, results.size()).mapToObj(i -> {
            var device = mock(AppSession.class);
            when(device.getPushToken()).thenReturn("device-" + i);
            when(sender.send(eq("device-" + i), any(), any(), any())).thenReturn(results.get(i));
            return device;
        }).toList();
        when(sessions.findByUserIdAndPushTokenIsNotNull(2L)).thenReturn(devices);
        var service = new AppPushService(sessions, channels, mock(NotificationGroupService.class), notifications, sender,
                mock(OutboxQueue.class), new TransactionTemplate(mock(PlatformTransactionManager.class)));

        assertThat(service.push(1L, 2L)).isEqualTo(done);
        for (int i = 0; i < results.size(); i++) {
            verify(sessions, results.get(i) == Result.GONE ? times(1) : never()).clearPushToken("device-" + i);
        }
    }
}
