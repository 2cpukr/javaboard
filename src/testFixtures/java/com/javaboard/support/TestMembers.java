package com.javaboard.support;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Members and administrators for a test in one line, instead of each test class building users, profiles and
 * password hashes by hand ({@link WebIntegrationTest#members()}; design review 08 R10). Usernames still differ per
 * test class, since classes with the same configuration share a database.
 */
public class TestMembers {

    private final UserRepository users;
    private final EntityManager entityManager;
    private final AdminUserRepository admins;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;
    private final Map<String, String> hashes = new HashMap<>();

    public TestMembers(ApplicationContext context) {
        this.users = context.getBean(UserRepository.class);
        this.entityManager = context.getBean(EntityManager.class);
        this.admins = context.getBean(AdminUserRepository.class);
        this.passwordEncoder = context.getBean(PasswordEncoder.class);
        this.transaction = context.getBean(TransactionTemplate.class);
    }

    /** An active member with a profile (the nickname others see) who signs in with the password. */
    public User member(String username, String password, String nickname) {
        return transaction.execute(status -> {
            var user = users.save(new User(username, hash(password)));
            entityManager.persist(new UserProfile(user, nickname));
            return user;
        });
    }

    /** Members with profiles, username → nickname, all with the same password. */
    public void members(String password, Map<String, String> nicknames) {
        nicknames.forEach((username, nickname) -> member(username, password, nickname));
    }

    /** Gives an account made earlier its nickname, or another one. */
    public void nickname(String username, String nickname) {
        transaction.executeWithoutResult(status -> {
            var user = users.findByUsername(username).orElseThrow();
            var profile = entityManager.find(UserProfile.class, user.getId());
            if (profile == null) {
                entityManager.persist(new UserProfile(user, nickname));
            } else {
                profile.setNickname(nickname);
            }
        });
    }

    /** An administrator account (no member profile) of the role, who signs in on the admin sign-in page. */
    public AdminUser admin(String username, String password, AdminRole role) {
        return admins.save(new AdminUser(users.save(new User(username, hash(password))), role));
    }

    /** Makes a member made earlier an administrator of the role, keeping their member account (an appointed admin). */
    public AdminUser appoint(String username, AdminRole role) {
        return transaction.execute(status -> admins.save(new AdminUser(users.findByUsername(username).orElseThrow(), role)));
    }

    /** The user's id, for a username made earlier. */
    public Long id(String username) {
        return users.findByUsername(username).orElseThrow().getId();
    }

    /** One hash per password: even the test cost of bcrypt adds up over many members. */
    private String hash(String password) {
        return password == null ? null : hashes.computeIfAbsent(password, passwordEncoder::encode);
    }
}
