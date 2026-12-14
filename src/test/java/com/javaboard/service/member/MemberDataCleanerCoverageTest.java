package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Attribute;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Purging a member deletes the {@code users} row, so every other entity that points at a user must be handled by
 * some {@link MemberDataCleaner}. A new module with such an entity fails here until it adds its cleaner.
 */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"},
        includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {MemberDataCleaner.class, com.javaboard.service.acl.AclRuleStore.class}))
class MemberDataCleanerCoverageTest {

    /** Administrators are never purged (only members are), so their rows need no cleaner. */
    private static final Set<Class<?>> NOT_PURGED = Set.of(User.class, AdminUser.class);

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private List<MemberDataCleaner> cleaners;

    @Test
    void everyEntityThatPointsAtAUserHasACleaner() {
        Set<Class<?>> pointing = new HashSet<>();
        for (var entity : entityManagerFactory.getMetamodel().getEntities()) {
            boolean refersToUser = entity.getAttributes().stream()
                    .filter(attribute -> attribute.getPersistentAttributeType() != Attribute.PersistentAttributeType.BASIC)
                    .anyMatch(attribute -> attribute.getJavaType() == User.class);
            // A read-only summary (ArticleSummary, MessageSummary) reads the table of an entity that has its cleaner.
            boolean readOnly = entity.getJavaType().isAnnotationPresent(org.hibernate.annotations.Immutable.class);
            if (refersToUser && !readOnly && !NOT_PURGED.contains(entity.getJavaType())) {
                pointing.add(entity.getJavaType());
            }
        }
        Set<Class<?>> covered = new HashSet<>();
        cleaners.forEach(cleaner -> covered.addAll(cleaner.entities()));

        assertThat(pointing).isNotEmpty();
        assertThat(covered).containsAll(pointing);
    }
}
