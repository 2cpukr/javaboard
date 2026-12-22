package com.javaboard.service.app;

import com.javaboard.service.member.MemberSelfService;
import org.springframework.stereotype.Service;

/**
 * A member replacing the username generated at SNS sign-up, the same on the web and in the app: the change
 * ({@link MemberSelfService#changeUsername}), then the end of the web sessions signed in under the old name, which
 * {@link OtherSignIns#end} could not find any more. The app and AI apps are signed in by account, not by name, and stay.
 */
@Service
public class UsernameChange {

    private final MemberSelfService members;
    private final OtherSignIns others;

    public UsernameChange(MemberSelfService members, OtherSignIns others) {
        this.members = members;
        this.others = others;
    }

    /** @param keepSessionId the web session the change is made in, or {@code null} when it is made in the app */
    public void change(Long userId, String username, String keepSessionId) {
        others.endWeb(members.changeUsername(userId, username), keepSessionId);
    }
}
