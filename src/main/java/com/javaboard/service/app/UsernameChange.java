package com.javaboard.service.app;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.reauth.ReauthProof;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/**
 * A member replacing the username generated at SNS sign-up, the same on the web and in the app: the change
 * ({@link MemberSelfService#changeUsername}), then the end of the web sessions signed in under the old name, which
 * {@link OtherSignIns#end} could not find any more. The app and AI apps are signed in by account, not by name, and stay.
 */
@Service
public class UsernameChange {

    private final MemberSelfService members;
    private final OtherSignIns others;
    private final UsernameTries tries;

    public UsernameChange(MemberSelfService members, OtherSignIns others, UsernameTries tries) {
        this.members = members;
        this.others = others;
        this.tries = tries;
    }

    /** On the web, whose page asked who the member is before it opened; {@code keepSessionId} is this browser's session. */
    public void onWeb(Long userId, String username, String keepSessionId) {
        others.endWeb(counted(userId, () -> members.changeUsername(userId, username)), keepSessionId);
    }

    /** In the app, whose request carries the password or, for an account without one, the {@code reauth} ticket. */
    public void inApp(Long userId, String username, String password, ReauthProof reauth, String path) {
        others.endWeb(counted(userId, () -> members.changeUsername(userId, username, password, reauth, path)), null);
    }

    /** The change, unless the member named taken usernames too often ({@link UsernameTries}). */
    private String counted(Long userId, Supplier<String> change) {
        tries.requireAllowed(userId);
        try {
            return change.get();
        } catch (BusinessException refused) {
            if (refused.getStatus() == HttpStatus.CONFLICT && "username".equals(refused.getField())) {
                tries.recordTaken(userId);
            }
            throw refused;
        }
    }
}
