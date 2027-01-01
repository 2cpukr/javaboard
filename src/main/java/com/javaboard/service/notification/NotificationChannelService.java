package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationChannel;
import com.javaboard.domain.notification.NotificationChannelSetting;
import com.javaboard.repository.notification.NotificationChannelSettingRepository;
import com.javaboard.security.AdminAccounts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Which ways of being told about new notifications a member wants ({@link NotificationChannel}); notifications
 * themselves are always kept. A channel without a saved choice is on.
 */
@Service
public class NotificationChannelService {

    private final NotificationChannelSettingRepository settings;
    private final AdminAccounts admins;

    public NotificationChannelService(NotificationChannelSettingRepository settings, AdminAccounts admins) {
        this.admins = admins;
        this.settings = settings;
    }

    /** Every channel the member can have and whether it is on, in declaration order. */
    @Transactional(readOnly = true)
    public Map<NotificationChannel, Boolean> choices(Long memberId) {
        var saved = new EnumMap<NotificationChannel, Boolean>(NotificationChannel.class);
        settings.findOf(memberId).forEach(setting -> saved.put(setting.getChannel(), setting.isEnabled()));
        var choices = new LinkedHashMap<NotificationChannel, Boolean>();
        offered(memberId).forEach(channel -> choices.put(channel, saved.getOrDefault(channel, true)));
        return choices;
    }

    /** The top administrator cannot sign in to the app, so app push is not theirs to choose. */
    private Set<NotificationChannel> offered(Long memberId) {
        return admins.isSuperAdmin(memberId) ? EnumSet.complementOf(EnumSet.of(NotificationChannel.APP_PUSH))
                : EnumSet.allOf(NotificationChannel.class);
    }

    @Transactional(readOnly = true)
    public boolean isOn(Long memberId, NotificationChannel channel) {
        return settings.findById(new NotificationChannelSetting.Key(memberId, channel))
                .map(NotificationChannelSetting::isEnabled).orElse(true);
    }

    /** Switches on exactly the given channels and off the others the member can have. */
    @Transactional
    public void choose(Long memberId, Set<NotificationChannel> on) {
        for (var channel : offered(memberId)) {
            set(memberId, channel, on.contains(channel));
        }
    }

    /** Switches one channel on or off (e.g. app push from the app). */
    @Transactional
    public void set(Long memberId, NotificationChannel channel, boolean enabled) {
        settings.findById(new NotificationChannelSetting.Key(memberId, channel)).ifPresentOrElse(
                setting -> setting.change(enabled),
                () -> settings.save(new NotificationChannelSetting(memberId, channel, enabled)));
    }
}
