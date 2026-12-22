package com.javaboard.service.app;

import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.settings.SiteSettingChangeCheck;
import org.springframework.stereotype.Component;

/**
 * Only super administrators change where an app sign-in ends ({@link AppSettings#SIGN_IN_CALLBACK_KEY}): whoever
 * receives the code there could sign in as the member.
 */
@Component
class SignInCallbackCheck implements SiteSettingChangeCheck {

    private final CurrentAdmin currentAdmin;

    SignInCallbackCheck(CurrentAdmin currentAdmin) {
        this.currentAdmin = currentAdmin;
    }

    @Override
    public void check(String key, String value) {
        if (AppSettings.SIGN_IN_CALLBACK_KEY.equals(key)) {
            currentAdmin.requireSuperAdmin();
        }
    }
}
