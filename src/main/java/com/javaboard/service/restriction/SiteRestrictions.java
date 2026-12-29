package com.javaboard.service.restriction;

import com.javaboard.exception.BusinessException;
import com.javaboard.exception.ProblemCode;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What super administrators close for a while on the admin screen 이용 제한 (moving the site, a heated matter), each by
 * itself: signing up, everything a member writes ({@link #readOnly}), and members signing in at all. Administrators
 * signed in at {@code /admin/login} are never held back. One notice and one end tell members why and until when; the
 * end only informs unless {@link #OPENS_ITSELF_KEY} is on: then everything counts as open from that moment, whatever is
 * stored. Refused in {@code security.restriction.SiteRestrictionFilter}, {@code SessionAccountGuard} and
 * {@code AppTokenAuthentication}; what the site does by itself (views, points, draws) asks {@link #readOnly}.
 */
@Component("siteRestrictions")
public class SiteRestrictions implements SiteSettingDefinitions {

    public static final String PAGE = "/admin/restrictions";
    public static final String SIGNUP_CLOSED_KEY = "restriction.signup_closed";
    public static final String READ_ONLY_KEY = "restriction.read_only";
    public static final String SIGN_IN_CLOSED_KEY = "restriction.member_sign_in_closed";
    public static final String NOTICE_KEY = "restriction.notice";
    public static final String ENDS_AT_KEY = "restriction.ends_at";
    public static final String OPENS_ITSELF_KEY = "restriction.opens_itself";
    public static final int MAX_NOTICE_LENGTH = 300;

    public static final String SIGNUP_CLOSED = "지금은 회원가입을 받지 않습니다.";
    public static final String READ_ONLY = "지금은 읽기만 할 수 있습니다.";
    public static final String SIGN_IN_CLOSED = "지금은 로그인할 수 없습니다.";
    static final String INVALID_NOTICE = "안내 글은 " + MAX_NOTICE_LENGTH + "자까지 쓸 수 있습니다.";
    static final String INVALID_ENDS_AT = "끝나는 때를 다시 입력하세요.";

    private static final String ON_SCREEN = " (관리자 > 이용 제한 화면에서 정함)";
    private static final SiteSettingDefinition SIGNUP = SiteSettingDefinition.bool(SIGNUP_CLOSED_KEY, false,
            "회원가입 중단: 아이디, SNS, 앱 가입을 모두 막음" + ON_SCREEN);
    private static final SiteSettingDefinition READING = SiteSettingDefinition.bool(READ_ONLY_KEY, false,
            "읽기 전용: 회원은 읽기만 하고 포인트와 조회수도 그대로. 관리자는 막히지 않음" + ON_SCREEN);
    private static final SiteSettingDefinition SIGN_IN = SiteSettingDefinition.bool(SIGN_IN_CLOSED_KEY, false,
            "회원 로그인 막기: 회원은 웹과 앱에서 로그인할 수 없고 가입도 할 수 없음. 관리자는 막히지 않음" + ON_SCREEN);
    private static final SiteSettingDefinition NOTICE = new SiteSettingDefinition(NOTICE_KEY, "STRING", "",
            "이용 제한 안내 글: 막은 동안 회원에게 보임" + ON_SCREEN, SiteRestrictions::notice, INVALID_NOTICE);
    private static final SiteSettingDefinition ENDS_AT = new SiteSettingDefinition(ENDS_AT_KEY, "STRING", "",
            "이용 제한이 끝나는 때: 비우면 안내하지 않음" + ON_SCREEN, SiteRestrictions::instant, INVALID_ENDS_AT);
    private static final SiteSettingDefinition OPENS_ITSELF = SiteSettingDefinition.bool(OPENS_ITSELF_KEY, false,
            "이용 제한 저절로 풀기: 끝나는 때가 되면 막은 것을 모두 풂" + ON_SCREEN);

    private final CachedSetting<Boolean> signupClosed;
    private final CachedSetting<Boolean> readOnly;
    private final CachedSetting<Boolean> signInClosed;
    private final CachedSetting<String> notice;
    private final CachedSetting<String> endsAt;
    private final CachedSetting<Boolean> opensItself;
    private final DisplayTime displayTime;

    public SiteRestrictions(SettingCache cache, DisplayTime displayTime) {
        this.signupClosed = cache.flag(SIGNUP);
        this.readOnly = cache.flag(READING);
        this.signInClosed = cache.flag(SIGN_IN);
        this.notice = cache.text(NOTICE);
        this.endsAt = cache.of(ENDS_AT_KEY, SiteRestrictions::instant, "");
        this.opensItself = cache.flag(OPENS_ITSELF);
        this.displayTime = displayTime;
    }

    /** With the other settings of signing in: only super administrators see and change them. */
    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public String settingsPage() {
        return PAGE;
    }

    /** Putting a settings file back must not close the site, or open it again. */
    @Override
    public boolean inFile(String key) {
        return false;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SIGNUP, READING, SIGN_IN, NOTICE, ENDS_AT, OPENS_ITSELF);
    }

    /** Whether nobody may sign up now: closed itself, or because a new member could not sign in. */
    public boolean signupClosed() {
        return on(signupClosed) || memberSignInClosed();
    }

    /** Whether members may only read now. */
    public boolean readOnly() {
        return on(readOnly);
    }

    /** Whether only administrators may be signed in now. */
    public boolean memberSignInClosed() {
        return on(signInClosed);
    }

    private boolean on(CachedSetting<Boolean> restriction) {
        return restriction.get() && !over();
    }

    /** Whether it all opened by itself at its end. */
    boolean over() {
        return opensItself.get() && endsAt().filter(end -> !Instant.now().isBefore(end)).isPresent();
    }

    /** What administrators wrote for members; empty when nothing. */
    public String notice() {
        return notice.get();
    }

    public Optional<Instant> endsAt() {
        return Optional.of(endsAt.get()).filter(value -> !value.isEmpty()).map(Instant::parse);
    }

    public boolean opensItself() {
        return opensItself.get();
    }

    /** {@code 1월 10일 오후 6시까지 (예정)}; {@code null} without an end still to come. */
    public String until() {
        return endsAt().filter(Instant.now()::isBefore).map(end -> displayTime.spoken(end) + "까지 (예정)").orElse(null);
    }

    /** The notice and the end after {@code refusal}, on one line. */
    public String said(String refusal) {
        return Stream.of(refusal, reason()).filter(part -> !part.isEmpty()).collect(Collectors.joining(" "));
    }

    /** The notice and the end on one line; empty without either. */
    public String reason() {
        return Stream.of(notice().replaceAll("\\s+", " "), Optional.ofNullable(until()).orElse(""))
                .filter(part -> !part.isEmpty()).collect(Collectors.joining(" "));
    }

    /** 403 with the notice while signing up is closed. */
    public void requireSignupOpen() {
        if (signupClosed()) {
            throw new SignupClosedException(said(SIGNUP_CLOSED));
        }
    }

    boolean signupClosedStored() {
        return signupClosed.get();
    }

    boolean readOnlyStored() {
        return readOnly.get();
    }

    boolean memberSignInClosedStored() {
        return signInClosed.get();
    }

    /** With a code of its own, so an app can tell it from other refusals. */
    private static final class SignupClosedException extends BusinessException {

        SignupClosedException(String message) {
            super(HttpStatus.FORBIDDEN, message);
        }

        @Override
        public String getCode() {
            return ProblemCode.SIGNUP_CLOSED;
        }
    }

    static Optional<String> notice(String value) {
        var text = value == null ? "" : value.replace("\r\n", "\n").strip();
        return text.length() <= MAX_NOTICE_LENGTH ? Optional.of(text) : Optional.empty();
    }

    /** A point in time in its standard form; empty text stays. */
    private static Optional<String> instant(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        try {
            return Optional.of(Instant.parse(value.strip()).toString());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
