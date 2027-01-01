package com.javaboard.security;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.session.security.web.authentication.SpringSessionRememberMeServices;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * "로그인 유지" on the member login page: a member who ticks it stays signed in on that browser for
 * {@value #DAYS_KEY} days after their last visit (30), instead of the usual session that ends 30 minutes after the
 * last request or when the browser closes. Site setting {@value #ENABLED_KEY} (on by default) shows or hides the box;
 * while it is off the parameter is ignored. Members only: the administrators' login never offers it. The box counts for
 * the SNS buttons too: their links carry it (site-ui/sign-in.js) and it waits in the session while the browser is at the
 * provider ({@link #onSocialStart}, {@link #onSocialSignIn}).
 * <p>
 * It is the same session, only kept longer (its row's idle time, and a session cookie that outlives the browser,
 * which Spring Session writes for a request carrying its remember-me attribute): no second token is stored, and
 * everything that ends a session still ends it (logout, a changed password, a blocked or withdrawn account,
 * {@link SessionAccountGuard}).
 */
@Component("keepSignedIn")
public class KeepSignedIn implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "login.keep_enabled";
    public static final String DAYS_KEY = "login.keep_days";
    /** The login form's check box, and the same choice on an SNS button's link. */
    public static final String PARAMETER = "keep";
    /** Session attribute (its name must not change, sessions are in the database): the box was ticked for the SNS sign-in under way. */
    private static final String SOCIAL_ATTRIBUTE = "javaboard.login.KEEP";
    static final NumberSetting DAYS = new NumberSetting(DAYS_KEY, 30, 1, 365);
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, true,
            "회원 로그인 화면에 \"로그인 유지\" 선택 표시 — 선택하고 로그인하면 그 브라우저에서 정한 기간(login.keep_days) 동안 로그인이 유지됩니다(끄면 "
                    + "모든 로그인은 30분 동안 쓰지 않거나 브라우저를 닫으면 풀림). 관리자 로그인에는 없습니다");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> days;
    private final KeptSignInDay signInDay;
    private final Duration usual;

    public KeepSignedIn(SettingCache settings, KeptSignInDay signInDay,
                        @Value("${spring.session.timeout:30m}") Duration usual) {
        this.usual = usual;
        this.signInDay = signInDay;
        this.enabled = settings.flag(ENABLED);
        this.days = settings.number(DAYS);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ENABLED, DAYS.definition("로그인 유지 기간(일, 1~365): \"로그인 유지\"를 선택한 로그인은 마지막으로 쓴 뒤 이 기간이 "
                + "지나면 풀립니다. 쓸 때마다 다시 이 기간만큼 늘어납니다", "로그인 유지 기간은 1~365 사이의 정수(일)로 입력하세요."));
    }

    /** Whether the login page shows the box. */
    public boolean enabled() {
        return enabled.get();
    }

    /** Before {@code next}: keeps the new session when the member asked for it and the site offers it. */
    public AuthenticationSuccessHandler onLogin(AuthenticationSuccessHandler next) {
        return (request, response, authentication) -> {
            keep(request);
            next.onAuthenticationSuccess(request, response, authentication);
        };
    }

    /**
     * Before {@code next}, for administrators: an ordinary session. One that signs in on a browser where a member is
     * kept signed in goes on in that member's session, which must not stay open for weeks with admin rights.
     */
    AuthenticationSuccessHandler notKept(AuthenticationSuccessHandler next) {
        return (request, response, authentication) -> {
            request.getSession().setMaxInactiveInterval((int) usual.toSeconds());
            next.onAuthenticationSuccess(request, response, authentication);
        };
    }

    /** An SNS sign-in starts: remembers whether the box was ticked, until {@link #onSocialSignIn}. */
    public void onSocialStart(HttpServletRequest request) {
        if (request.getParameter(PARAMETER) != null) {
            request.getSession().setAttribute(SOCIAL_ATTRIBUTE, true);
        } else if (request.getSession(false) != null) {
            request.getSession(false).removeAttribute(SOCIAL_ATTRIBUTE);
        }
    }

    /** The browser was signed in through an SNS account: keeps the new session when the box was ticked at the start. */
    void onSocialSignIn(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(SOCIAL_ATTRIBUTE) != null) {
            session.removeAttribute(SOCIAL_ATTRIBUTE);
            keep(request, session);
        }
    }

    /**
     * The browser only went to an SNS and back: its session goes on under a new id, whose cookie must outlive the
     * browser again when the member is kept signed in.
     */
    void goOn(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null && KeptSignInDay.kept(session)) {
            request.setAttribute(SpringSessionRememberMeServices.REMEMBER_ME_LOGIN_ATTR, true);
        }
    }

    void keep(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null && request.getParameter(PARAMETER) != null) {
            keep(request, session);
        }
    }

    private void keep(HttpServletRequest request, HttpSession session) {
        if (enabled()) {
            session.setMaxInactiveInterval((int) Duration.ofDays(days.get()).toSeconds());
            signInDay.signedIn(session);
            request.setAttribute(SpringSessionRememberMeServices.REMEMBER_ME_LOGIN_ATTR, true);
        }
    }
}
