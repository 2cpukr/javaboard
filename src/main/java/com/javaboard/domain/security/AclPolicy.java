package com.javaboard.domain.security;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One access rule ({@code acl_policies}): on a resource ({@code resource_type} + {@code resource_key}, e.g.
 * {@code BOARD} + {@code 12} or {@code ADMIN_MENU} + {@code members}), {@code action} is allowed or denied for a
 * subject. Rules are evaluated by {@code MemberAclService} (member resources) and {@code AdminMenuAccess} (admin
 * menus); a smaller {@code priority} wins, and DENY wins at the same priority.
 */
@Entity
@Table(
    name = "acl_policies",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_acl_rule",
        columnNames = {"resource_type", "resource_key", "action", "subject_type", "subject_key"}
    )
)
public class AclPolicy {

    /** The priority of rules saved from the admin screens. */
    public static final int DEFAULT_PRIORITY = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "resource_type", nullable = false, length = 50)
    private String resourceType;

    @Column(name = "resource_key", nullable = false, length = 100)
    private String resourceKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AclPermission action;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 20)
    private AclSubjectType subjectType;

    @Column(name = "subject_key", nullable = false, length = 100)
    private String subjectKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AclEffect effect = AclEffect.ALLOW;

    @Column(nullable = false)
    private Integer priority = DEFAULT_PRIORITY;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AclPolicy() {
    }

    public AclPolicy(String resourceType, String resourceKey, AclPermission action,
                     AclSubjectType subjectType, String subjectKey, AclEffect effect, Integer priority) {
        this.resourceType = resourceType;
        this.resourceKey = resourceKey;
        this.action = action;
        this.subjectType = subjectType;
        this.subjectKey = subjectKey;
        this.effect = effect != null ? effect : AclEffect.ALLOW;
        this.priority = priority != null ? priority : DEFAULT_PRIORITY;
    }

    /** An ALLOW rule at the default priority. */
    public static AclPolicy allow(String resourceType, String resourceKey, AclPermission action,
                                  AclSubjectType subjectType, String subjectKey) {
        return new AclPolicy(resourceType, resourceKey, action, subjectType, subjectKey, AclEffect.ALLOW, DEFAULT_PRIORITY);
    }

    /**
     * Whether this is a rule the admin screens show and replace (ALLOW at the default priority); DENY rules and rules
     * at other priorities are kept when a screen saves.
     */
    public boolean isDefaultAllow() {
        return effect == AclEffect.ALLOW && priority != null && priority == DEFAULT_PRIORITY;
    }

    /**
     * Whether the other rule is about the same resource, action and subject ({@code uq_acl_rule}): only one of them
     * can be stored, whatever their effects.
     */
    public boolean sameRuleAs(AclPolicy other) {
        return resourceType.equals(other.resourceType) && resourceKey.equals(other.resourceKey)
                && action == other.action && subjectType == other.subjectType && subjectKey.equals(other.subjectKey);
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getResourceType() { return resourceType; }
    public String getResourceKey() { return resourceKey; }
    public AclPermission getAction() { return action; }
    public AclSubjectType getSubjectType() { return subjectType; }
    public String getSubjectKey() { return subjectKey; }
    public AclEffect getEffect() { return effect; }
    public Integer getPriority() { return priority; }
    public Instant getCreatedAt() { return createdAt; }

}
