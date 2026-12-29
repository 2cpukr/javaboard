package com.javaboard.service.restriction;

import com.javaboard.dto.restriction.SiteRestrictionRequest;
import com.javaboard.dto.restriction.SiteRestrictionView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The 이용 제한 screen (menu {@value #MENU}, super administrators only: it can close the site to every member). Saved
 * through {@link SettingChanges}, so each change is audited by key.
 */
@Service
public class SiteRestrictionAdminService {

    public static final String MENU = "restrictions";
    static final String END_NEEDED = "저절로 풀려면 끝나는 때를 정하세요.";
    static final String END_PAST = "이미 지난 때라 바로 풀립니다. 끝나는 때를 다시 정하세요.";

    private final SiteRestrictions restrictions;
    private final SettingChanges changes;
    private final DisplayTime displayTime;

    public SiteRestrictionAdminService(SiteRestrictions restrictions, SettingChanges changes, DisplayTime displayTime) {
        this.restrictions = restrictions;
        this.changes = changes;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public SiteRestrictionView view() {
        // Closed by itself, not because members may not sign in: the box shows its own switch.
        boolean signup = restrictions.signupClosedStored() && !restrictions.over();
        boolean reading = restrictions.readOnly();
        boolean signIn = restrictions.memberSignInClosed();
        var closed = Stream.of(signup ? "가입 중단" : "", reading ? "읽기 전용" : "", signIn ? "회원 로그인 막기" : "")
                .filter(name -> !name.isEmpty()).collect(Collectors.joining(", "));
        return new SiteRestrictionView(signup, reading, signIn, closed, restrictions.notice(),
                displayTime.toInput(restrictions.endsAt().orElse(null)), restrictions.opensItself());
    }

    @Transactional
    public void save(SiteRestrictionRequest request) {
        var end = displayTime.fromInput(request.endsAt());
        if (end.isEmpty() && !request.endsAt().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", SiteRestrictions.INVALID_ENDS_AT);
        }
        if (request.opensItself() && end.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", END_NEEDED);
        }
        boolean closing = request.signupClosed() || request.readOnly() || request.memberSignInClosed();
        if (closing && request.opensItself() && !Instant.now().isBefore(end.orElseThrow())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", END_PAST);
        }
        var notice = SiteRestrictions.notice(request.notice()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "notice", SiteRestrictions.INVALID_NOTICE));
        changes.saveIfChanged(SiteRestrictions.NOTICE_KEY, restrictions.notice(), notice);
        changes.saveIfChanged(SiteRestrictions.ENDS_AT_KEY, restrictions.endsAt().map(Instant::toString).orElse(""),
                end.map(Instant::toString).orElse(""));
        changes.saveIfChanged(SiteRestrictions.OPENS_ITSELF_KEY, String.valueOf(restrictions.opensItself()),
                String.valueOf(request.opensItself()));
        changes.saveIfChanged(SiteRestrictions.SIGNUP_CLOSED_KEY, String.valueOf(restrictions.signupClosedStored()),
                String.valueOf(request.signupClosed()));
        changes.saveIfChanged(SiteRestrictions.READ_ONLY_KEY, String.valueOf(restrictions.readOnlyStored()),
                String.valueOf(request.readOnly()));
        changes.saveIfChanged(SiteRestrictions.SIGN_IN_CLOSED_KEY, String.valueOf(restrictions.memberSignInClosedStored()),
                String.valueOf(request.memberSignInClosed()));
    }
}
