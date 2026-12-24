package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The level one member had before the latest {@link MemberLevelChange} (V131), and whether they were waiting for an
 * email verification, which such a change ends. Written and read by bulk queries only.
 */
@Entity
@Table(name = "member_levels_before")
public class MemberLevelBefore {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "old_level", nullable = false)
    private Integer oldLevel;

    /** The level the change gave them; a member at another one now was changed since, and undoing leaves them alone. */
    @Column(name = "new_level", nullable = false)
    private Integer newLevel;

    @Column(name = "signup_pending", nullable = false)
    private Boolean signupPending;

    @Column(name = "email_change_pending", nullable = false)
    private Boolean emailChangePending;

    protected MemberLevelBefore() {
    }
}
