package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EmbeddableType;
import jakarta.persistence.metamodel.SingularAttribute;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Purging a member empties the {@code users} row, so every other entity that points at a user, by reference or by
 * number, must be handled by some {@link MemberDataCleaner}. A new module with such an entity fails here until it adds
 * its cleaner.
 */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"},
        includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {MemberDataCleaner.class, com.javaboard.service.acl.AclRuleStore.class}))
class MemberDataCleanerCoverageTest {

    /** Administrators are never purged (only members are), so their rows need no cleaner. */
    private static final Set<Class<?>> NOT_PURGED = Set.of(User.class, AdminUser.class);

    /** Names of a column that keeps a user's number, in an entity or in its composite key. */
    private static final Pattern USER_NUMBER = Pattern.compile(
            "(.*[a-z])?(user|member|author|writer|sender|receiver|recipient|reporter|handler|actor|owner|manager|admin|blocker|blocked)Id"
                    + "|[a-z]+By", Pattern.CASE_INSENSITIVE);

    /** Numbers that need no cleaner, and why. */
    private static final Set<String> NOT_A_MEMBERS_TRACE = Set.of(
            // The administrator's row, not the member's: it goes with that row (V169), before a purge can come.
            "AdminMenuPin.adminUserId",
            // The administrator who made the mailing, and how far a mailing under way has come.
            "MarketingCampaign.senderId", "MarketingCampaign.lastUserId",
            // The administrator who changed the levels; the row goes with the next change.
            "MemberLevelChange.changedBy");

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

    /** The same for a number kept without a reference to {@link User}, which the JPA model does not tell apart by type. */
    @Test
    void everyEntityThatKeepsAUsersNumberHasACleaner() {
        Set<Class<?>> covered = new HashSet<>();
        cleaners.forEach(cleaner -> covered.addAll(cleaner.entities()));

        var found = new TreeSet<String>();
        var missing = new TreeSet<String>();
        for (var entity : entityManagerFactory.getMetamodel().getEntities()) {
            var type = entity.getJavaType();
            if (type.isAnnotationPresent(org.hibernate.annotations.Immutable.class) || NOT_PURGED.contains(type)) {
                continue;
            }
            entity.getAttributes().stream()
                    .flatMap(attribute -> attribute instanceof SingularAttribute<?, ?> one
                            && one.getType() instanceof EmbeddableType<?> key ? key.getAttributes().stream() : Stream.of(attribute))
                    .filter(attribute -> attribute.getJavaType() == Long.class || attribute.getJavaType() == long.class)
                    .filter(attribute -> USER_NUMBER.matcher(attribute.getName()).matches())
                    .map(attribute -> type.getSimpleName() + "." + attribute.getName())
                    .forEach(name -> {
                        found.add(name);
                        if (!covered.contains(type)) {
                            missing.add(name);
                        }
                    });
        }

        assertThat(found).as("a plain number, and one in a composite key").contains("ServerError.userId", "ArticleVote.userId");
        assertThat(missing).as("add a MemberDataCleaner, or say above why none is needed")
                .containsExactlyInAnyOrderElementsOf(NOT_A_MEMBERS_TRACE);
    }
}
