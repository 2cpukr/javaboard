package com.javaboard.service.audit;

import com.javaboard.domain.audit.AuditActionType;

import java.util.List;

/**
 * Audit actions a module outside the core (a site repository) adds: a bean of this type lists them, and
 * {@link AuditActions} makes them known to {@link AuditRecorder} (administrators', members' and board actions) and to
 * the audit log screens (the "작업 구분" choice and the badge color), without changing the core's {@code AuditAction}.
 */
public interface AuditActionSource {

    List<? extends AuditActionType> auditActions();
}
