package com.javaboard.security.social;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.service.settings.SiteSettingChangeWarning;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Turning off an SNS login ({@code social.<id>.enabled} = false) warns how many members could no longer sign in:
 * active members linked to it who have no password and no other SNS that is still offered. Only for a provider
 * offered now; saving is not blocked.
 */
@Component
public class SocialLoginOffWarning implements SiteSettingChangeWarning {

    /** Stands for "no other provider" so the query never gets an empty list. */
    private static final String NONE = "";
    private static final String PREFIX = "social.";
    private static final String SUFFIX = ".enabled";

    private final SocialProviders providers;
    private final UserOAuthAccountRepository accounts;

    public SocialLoginOffWarning(SocialProviders providers, UserOAuthAccountRepository accounts) {
        this.providers = providers;
        this.accounts = accounts;
    }

    @Override
    public Optional<String> warning(String key, String value) {
        if (!"false".equals(value)) {
            return Optional.empty();
        }
        if (!key.startsWith(PREFIX) || !key.endsWith(SUFFIX) || key.length() <= PREFIX.length() + SUFFIX.length()) {
            return Optional.empty();
        }
        String id = key.substring(PREFIX.length(), key.length() - SUFFIX.length());
        // A provider not offered now (no credentials, or already off) changes nothing when turned off.
        return providers.enabled().stream().filter(provider -> provider.id().equals(id)).findFirst()
                .flatMap(this::count);
    }

    private Optional<String> count(SocialProvider provider) {
        List<String> others = providers.enabled().stream().map(SocialProvider::id)
                .filter(id -> !id.equals(provider.id())).toList();
        long members = accounts.countOnlyLoginWith(provider.id(), others.isEmpty() ? List.of(NONE) : others,
                MemberStatus.ACTIVE);
        if (members == 0) {
            return Optional.empty();
        }
        return Optional.of(provider.label() + "로만 로그인하는 회원이 " + members + "명 있습니다. 끄면 이 회원들은 "
                + "로그인할 수 없습니다. 비밀번호를 정했거나 다른 SNS를 함께 연결한 회원은 괜찮습니다.");
    }
}
