package com.javaboard.domain.audit;

/**
 * An audit action: what was done, the table it is written to and, for administrators' and board actions, the endpoint
 * and the kind of record it changed. The core's actions are {@link AuditAction}; a site repository adds its own (an
 * enum implementing this) with an {@code AuditActionSource} bean, and records them through {@code AuditRecorder} like
 * the core's. The name is stored ({@code action}, 60 characters at most) and must not repeat another action's.
 */
public interface AuditActionType {

    /** The stored name, e.g. {@code SITE_SETTING_UPDATE}; a site's should start with its own prefix. */
    String name();

    /** The audit table the action is written to. */
    AuditLogKind kind();

    /** HTTP method of the audited endpoint, or {@code null}. */
    String httpMethod();

    /** Path pattern of the audited endpoint, or {@code null}. */
    String path();

    /** Kind of record the action changes ({@code target_type}), or {@code null}. */
    String targetType();

    /**
     * Badge classes on the audit log screens (Tailwind classes already used on the admin screens, e.g.
     * {@code bg-indigo-50 text-indigo-700 ring-indigo-200}); {@code null} for the neutral color.
     */
    default String badgeClasses() {
        return null;
    }
}
