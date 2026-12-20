package com.javaboard.security.password;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** A member moved with an old MySQL password hash signs in with that password, and from then on has bcrypt. */
class MigratedPasswordSignInWebTest extends WebIntegrationTest {

    @Autowired
    private UserRepository users;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private MigratedPasswordEncoder encoder;
    @Autowired
    private MysqlPasswordHash mysql;

    @Test
    void theOldPasswordSignsInOnceAndTheHashBecomesBcrypt() throws Exception {
        transactions.executeWithoutResult(status -> {
            var user = users.save(new User("migrated-member", encoder.migrated("mysql", mysql.hash("old-pass-1"))));
            entityManager.persist(new UserProfile(user, "옮겨온회원"));
        });

        assertThat(loginRedirect(browser(), "migrated-member", "wrong-pass-1")).startsWith("/login");
        assertThat(hash()).startsWith("{mysql}");

        loginMember(browser(), "migrated-member", "old-pass-1");
        assertThat(hash()).startsWith("$2");
        assertThat(encoder.matches("old-pass-1", hash())).isTrue();

        loginMember(browser(), "migrated-member", "old-pass-1");
    }

    private String hash() {
        return jdbcTemplate.queryForObject("select password_hash from users where username = 'migrated-member'",
                String.class);
    }
}
