package com.javaboard.service.audit;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditActionType;
import com.javaboard.domain.audit.AuditLogKind;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every audit action: the core's {@link AuditAction} first, then those of {@link AuditActionSource} beans (site
 * repositories). Names must be unique and fit the {@code action} column; a source's action may not be a security one
 * (sign-ins and refusals are the core's). Templates use it as {@code @auditActions}.
 */
@Component("auditActions")
public class AuditActions {

    static final int MAX_NAME = 60;

    private final Map<String, AuditActionType> byName = new LinkedHashMap<>();

    public AuditActions(List<AuditActionSource> sources) {
        Arrays.stream(AuditAction.values()).forEach(this::add);
        for (var source : sources) {
            for (AuditActionType action : source.auditActions()) {
                if (action.kind() == AuditLogKind.SECURITY) {
                    throw new IllegalStateException("A site audit action cannot be a security one: " + action.name());
                }
                add(action);
            }
        }
    }

    private void add(AuditActionType action) {
        if (action.name().length() > MAX_NAME) {
            throw new IllegalStateException("Audit action name longer than " + MAX_NAME + ": " + action.name());
        }
        if (byName.putIfAbsent(action.name(), action) != null) {
            throw new IllegalStateException("Audit action defined twice: " + action.name());
        }
    }

    /** Whether the action is this one known by its name (not another with the same name). */
    public boolean known(AuditActionType action) {
        return byName.get(action.name()) == action;
    }

    public Optional<AuditActionType> find(String name) {
        return Optional.ofNullable(byName.get(name));
    }

    /** The names of a table's actions, the core's in declaration order first, for the "작업 구분" choice. */
    public List<String> names(AuditLogKind kind) {
        var names = new ArrayList<String>();
        byName.values().stream().filter(action -> action.kind() == kind).forEach(action -> names.add(action.name()));
        return names;
    }
}
