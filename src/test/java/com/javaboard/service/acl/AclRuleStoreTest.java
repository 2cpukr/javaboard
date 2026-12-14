package com.javaboard.service.acl;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rules kept in memory ({@link AclRuleStore}): read once and then answered without a query, a resource without rules
 * kept too, and every change through the store seen at once (also by a check made before the change committed).
 */
@TestPropertySource(properties = {"javaboard.acl.rules-cache-ttl=60s",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
class AclRuleStoreTest extends WebIntegrationTest {

    private static final String KEY = "880001";
    private static final AclResourceRef BOARD = new AclResourceRef("BOARD", KEY);

    @Autowired
    private AclRuleStore store;

    @Autowired
    private AclPolicyRepository repository;

    @Autowired
    private MemberAclService acl;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void rulesAreReadOnceAndChangesThroughTheStoreShowAtOnce() {
        assertThat(acl.hasPermission(null, "BOARD", KEY, AclPermission.READ)).as("no rules anywhere").isFalse();
        assertThat(statements(() -> store.rulesOn(List.of(BOARD)))).as("a resource without rules is kept too").isZero();

        transactions.executeWithoutResult(status -> store.replaceDefaultAllow(List.of(),
                List.of(AclPolicy.allow("BOARD", KEY, AclPermission.READ, AclSubjectType.LEVEL, "1"))));
        assertThat(acl.hasPermission(null, "BOARD", KEY, AclPermission.READ)).as("the new rule").isTrue();
        assertThat(statements(() -> assertThat(store.rulesOf(BOARD)).hasSize(1))).as("kept again").isZero();

        transactions.executeWithoutResult(status -> store.deleteByResource("BOARD", KEY));
        assertThat(acl.hasPermission(null, "BOARD", KEY, AclPermission.READ)).as("the rule removed").isFalse();
    }

    @Test
    void aRuleSavedPastTheStoreIsSeenOnlyAfterTheTime() {
        var key = "880002";
        var resource = new AclResourceRef("BOARD", key);
        assertThat(store.rulesOf(resource)).isEmpty();
        repository.save(AclPolicy.allow("BOARD", key, AclPermission.READ, AclSubjectType.LEVEL, "1"));
        assertThat(store.rulesOf(resource)).as("kept: every change must go through the store").isEmpty();
        transactions.executeWithoutResult(status -> store.deleteBySubject(AclSubjectType.USER, "880002"));
        assertThat(store.rulesOf(resource)).as("any change forgets every kept rule").hasSize(1);
        repository.deleteAll(store.rulesOf(resource));
    }

    private long statements(Runnable action) {
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        action.run();
        return statistics.getPrepareStatementCount();
    }
}
