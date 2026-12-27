package com.javaboard.service.member;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * How many mails members may get and how long what is in them works, changed on the settings screen: how many of each
 * kind one member gets a day, the wait between two of the same kind, the lifetimes of a confirmation code and a
 * password reset link, and the number of mails a day at which administrators are told (nothing is held back then).
 * {@link EmailTokens} applies the limits. Bean {@code memberMailSettings} for the templates.
 */
@Component
public class MemberMailSettings implements SiteSettingDefinitions {

    public static final NumberSetting DAILY_ALERT = new NumberSetting("mail.daily_alert", 500, 0, 100_000);
    public static final NumberSetting VERIFICATION_LIMIT = memberLimit("mail.verification_member_limit", 5);
    public static final NumberSetting REAUTH_LIMIT = memberLimit("mail.reauth_member_limit", 10);
    public static final NumberSetting FIND_USERNAME_LIMIT = memberLimit("mail.find_username_member_limit", 10);
    public static final NumberSetting PASSWORD_RESET_LIMIT = memberLimit("mail.password_reset_member_limit", 10);
    public static final NumberSetting RESEND_WAIT = new NumberSetting("mail.resend_wait_minutes", 1, 1, 60);
    public static final NumberSetting REAUTH_MINUTES = new NumberSetting("mail.reauth_minutes", 10, 1, 60);
    public static final NumberSetting PASSWORD_RESET_HOURS = new NumberSetting("mail.password_reset_hours", 1, 1, 24);

    private final CachedSetting<Integer> dailyAlert;
    private final CachedSetting<Integer> verificationLimit;
    private final CachedSetting<Integer> reauthLimit;
    private final CachedSetting<Integer> findUsernameLimit;
    private final CachedSetting<Integer> passwordResetLimit;
    private final CachedSetting<Integer> resendWait;
    private final CachedSetting<Integer> reauthMinutes;
    private final CachedSetting<Integer> passwordResetHours;

    public MemberMailSettings(SettingCache cache) {
        this.dailyAlert = cache.number(DAILY_ALERT);
        this.verificationLimit = cache.number(VERIFICATION_LIMIT);
        this.reauthLimit = cache.number(REAUTH_LIMIT);
        this.findUsernameLimit = cache.number(FIND_USERNAME_LIMIT);
        this.passwordResetLimit = cache.number(PASSWORD_RESET_LIMIT);
        this.resendWait = cache.number(RESEND_WAIT);
        this.reauthMinutes = cache.number(REAUTH_MINUTES);
        this.passwordResetHours = cache.number(PASSWORD_RESET_HOURS);
    }

    private static NumberSetting memberLimit(String key, int defaultValue) {
        return new NumberSetting(key, defaultValue, 1, 100);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MAIL;
    }

    @Override
    public List<String> startingOrder() {
        return siteSettings().stream().map(SiteSettingDefinition::key).toList();
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                DAILY_ALERT.definition("하루에 보낸 회원 메일(가입 인증, 본인 확인 코드, 아이디·비밀번호 찾기)이 이 수에 닿으면 관리자 알림을 한 번 남김. 메일은 계속 보냄 (0이면 알림 없음)",
                        "하루 메일 알림 기준은 0~100000통이어야 합니다(0이면 알림 없음)."),
                limitDefinition(VERIFICATION_LIMIT, "가입 인증 메일을"),
                limitDefinition(REAUTH_LIMIT, "본인 확인 코드 메일을"),
                limitDefinition(FIND_USERNAME_LIMIT, "아이디 찾기 메일을"),
                limitDefinition(PASSWORD_RESET_LIMIT, "비밀번호 재설정 메일을"),
                RESEND_WAIT.definition("같은 회원에게 같은 메일을 다시 보내기까지 기다리는 시간(분, 1~60)", "다시 보내기 간격은 1~60분이어야 합니다."),
                REAUTH_MINUTES.definition("본인 확인 코드 유효 시간(분, 1~60)", "본인 확인 코드 유효 시간은 1~60분이어야 합니다."),
                PASSWORD_RESET_HOURS.definition("비밀번호 재설정 링크 유효 시간(시간, 1~24)",
                        "비밀번호 재설정 링크 유효 시간은 1~24시간이어야 합니다."));
    }

    private static SiteSettingDefinition limitDefinition(NumberSetting setting, String mail) {
        return setting.definition(mail + " 회원마다 하루에 몇 통까지 보낼지 (1~100)", "회원마다 하루 한도는 1~100통이어야 합니다.");
    }

    /** Mails a day at which administrators are told; 0 = never. */
    public int dailyAlert() { return dailyAlert.get(); }
    public int verificationLimit() { return verificationLimit.get(); }
    public int reauthLimit() { return reauthLimit.get(); }
    public int findUsernameLimit() { return findUsernameLimit.get(); }
    public int passwordResetLimit() { return passwordResetLimit.get(); }
    public Duration resendWait() { return Duration.ofMinutes(resendWait.get()); }
    public Duration reauthLifetime() { return Duration.ofMinutes(reauthMinutes.get()); }
    public Duration passwordResetLifetime() { return Duration.ofHours(passwordResetHours.get()); }
}
