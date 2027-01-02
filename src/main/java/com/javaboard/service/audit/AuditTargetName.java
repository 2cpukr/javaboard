package com.javaboard.service.audit;

import java.util.Optional;

/**
 * Tells the audit log screens what a changed record is called now, for one kind of record ({@code target_type}); one bean
 * in the feature that owns it. The logs keep only its number. A member is not named: their nickname is masked on the
 * screens until "개인정보 보기", which is audited.
 */
public interface AuditTargetName {

    /** The {@code target_type} it names, e.g. {@code BOARD}. */
    String type();

    /** The record's name, or empty when there is no such record any more. */
    Optional<String> name(String targetId);

    /** The number written as a target id, or empty when it is not one. */
    static Optional<Long> number(String targetId) {
        return targetId != null && targetId.matches("\\d{1,18}") ? Optional.of(Long.valueOf(targetId)) : Optional.empty();
    }
}
