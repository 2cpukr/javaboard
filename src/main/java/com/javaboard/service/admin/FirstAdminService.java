package com.javaboard.service.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.AccountService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The first super administrator of a new site ({@code java -jar javaboard.jar --create-admin}). Works only while the
 * site has no super administrator, so it never adds a second one or takes over an existing account: after that,
 * administrators are added on the admin screens. The email is left for the admin screens.
 */
@Service
public class FirstAdminService {

    private static final Pattern USERNAME = Pattern.compile(AccountRules.USERNAME_PATTERN);
    private static final Pattern PASSWORD = Pattern.compile(AccountRules.PASSWORD_PATTERN);

    private final AdminUserRepository adminUserRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountService accountService;
    private final AdminProfiles profiles;

    public FirstAdminService(AdminUserRepository adminUserRepository, UserRepository userRepository,
                             PasswordEncoder passwordEncoder, AccountService accountService, AdminProfiles profiles) {
        this.accountService = accountService;
        this.profiles = profiles;
        this.adminUserRepository = adminUserRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Whether any super administrator exists (active or not): then this command does nothing. */
    @Transactional(readOnly = true)
    public boolean hasSuperAdmin() {
        return adminUserRepository.existsByAdminRole(AdminRole.SUPER_ADMIN);
    }

    /** What is wrong with this username, if anything. */
    @Transactional(readOnly = true)
    public Optional<String> usernameProblem(String username) {
        String normalized = AccountRules.normalizeUsername(username);
        if (normalized == null || !USERNAME.matcher(normalized).matches()) {
            return Optional.of(AccountRules.USERNAME_MESSAGE);
        }
        if (userRepository.existsByUsername(normalized)) {
            return Optional.of("이미 있는 아이디입니다.");
        }
        return Optional.empty();
    }

    /** What is wrong with this nickname for that username, if anything. */
    @Transactional(readOnly = true)
    public Optional<String> nicknameProblem(String nickname, String username) {
        return profiles.problem(AccountRules.normalizeNickname(nickname), AccountRules.normalizeUsername(username));
    }

    /** What is wrong with this password, if anything. */
    public Optional<String> passwordProblem(String password) {
        return password != null && PASSWORD.matcher(password).matches()
                ? Optional.empty() : Optional.of(AccountRules.PASSWORD_MESSAGE);
    }

    /** Makes the super administrator, or refuses when one exists or the values break the account rules. */
    @Transactional
    public String create(String username, String nickname, String password) {
        if (hasSuperAdmin()) {
            throw new IllegalStateException("최고 관리자가 이미 있습니다. 관리자는 관리자 화면 \"관리자 관리\"에서 더하세요.");
        }
        usernameProblem(username).or(() -> nicknameProblem(nickname, username)).or(() -> passwordProblem(password)).ifPresent(problem -> {
            throw new IllegalArgumentException(problem);
        });
        String normalized = AccountRules.normalizeUsername(username);
        var user = userRepository.save(new User(normalized, passwordEncoder.encode(password)));
        accountService.createProfile(user, AccountRules.normalizeNickname(nickname), null);
        adminUserRepository.save(new AdminUser(user, AdminRole.SUPER_ADMIN));
        return normalized;
    }
}
