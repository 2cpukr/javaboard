package com.javaboard.domain.notification;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Every kind of notification belongs to one group a member can find it in. */
class NotificationGroupTest {

    @Test
    void everyTypeIsInExactlyOneGroup() {
        assertThat(NotificationType.values()).allSatisfy(type -> assertThat(Arrays.stream(NotificationGroup.values())
                .filter(group -> group.types().contains(type))).as(type.name()).hasSize(1));
    }

    @Test
    void whatIsAnnouncedLeavesOutTheSilentGroupsAndThoseSwitchedOffButNeverTheAiApps() {
        assertThat(NotificationGroup.announcedTypes(Set.of())).containsExactlyInAnyOrderElementsOf(
                EnumSet.complementOf(EnumSet.of(NotificationType.POINT, NotificationType.POINT_GIFT,
                        NotificationType.COLLECTION_PICKED, NotificationType.COLLECTION_TAKEDOWN)));
        assertThat(NotificationGroup.announcedTypes(EnumSet.of(NotificationGroup.SITE_NEWS)))
                .doesNotContain(NotificationType.NOTICE, NotificationType.MARKETING, NotificationType.MARKETING_CONSENT)
                .contains(NotificationType.AI_WRITE, NotificationType.COMMENT);
        assertThat(NotificationGroup.AI_APPS.choosable()).isFalse();
    }
}
