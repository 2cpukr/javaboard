package com.javaboard.service.acl;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.acl.AclGrantRequest;
import com.javaboard.dto.acl.AclMatrixView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.acl.subject.AclSubjectSource;
import com.javaboard.service.acl.subject.AclSubjectSources;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Reads and replaces the permissions of member resources, for any admin screen (a board's or a board group's
 * permission table): as a checkbox table ({@link #matrix}) and back ({@link #replace}). Viewing needs READ and
 * saving MANAGE on the admin menu that owns the resource type (checked before saying whether the resource exists);
 * saving is audited as {@code ACL_UPDATE} with the rules added and removed, in the same transaction. Who can be
 * granted, and the table's rows, come from the {@link AclSubjectSources} beans. Only ALLOW rules at the default priority are shown
 * and replaced here; other rules (DENY, other priorities, subjects without a row) are kept and counted as
 * {@code hiddenRules}, and a checked
 * box clashing with one of them is not saved (one rule per resource, action and subject).
 */
@Service
public class AclRuleService {

    /** Rules listed per side in the audit detail; more are counted. */
    static final int AUDITED_RULES = 50;
    static final String NOT_GRANTABLE = "맡길 수 없는 회원입니다(차단·탈퇴한 회원, 또는 이미 모든 것을 할 수 있는 최고 관리자).";
    static final String NOTHING_TO_COPY = "가져올 수 있는 권한이 없습니다. 권한은 빼고 가져온 뒤 따로 정해 주세요.";

    private final AclPolicyRepository rules;
    private final AclRuleStore ruleStore;
    private final AclResourceTypes resourceTypes;
    private final AclSubjectSources subjects;
    private final AdminMenuAccess adminMenuAccess;
    private final AuditRecorder auditRecorder;
    private final MemberLookup members;
    private final AclFamily family;

    public AclRuleService(AclPolicyRepository rules, AclResourceTypes resourceTypes, AclSubjectSources subjects,
                          AdminMenuAccess adminMenuAccess, AuditRecorder auditRecorder, AclRuleStore ruleStore,
                          MemberLookup members, AclFamily family) {
        this.family = family;
        this.members = members;
        this.ruleStore = ruleStore;
        this.rules = rules;
        this.resourceTypes = resourceTypes;
        this.subjects = subjects;
        this.adminMenuAccess = adminMenuAccess;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public AclMatrixView matrix(AclResourceRef resource) {
        var type = authorize(resource, AclPermission.READ);
        return view(resource, type);
    }

    /**
     * Saves the table as the administrator left it: {@link #replace}, but one that says exactly what the resource would
     * follow without rules of its own is not kept as its own, so that it goes on with its parent. Compared rule by rule,
     * also the ones that change nothing today (a member group beside "회원만"), and not with rules the table hides.
     */
    @Transactional
    public AclMatrixView save(AclResourceRef resource, Collection<AclGrantRequest> grants) {
        authorize(resource, AclPermission.MANAGE);
        var above = family.above(resource);
        boolean same = !above.isEmpty() && above.stream().allMatch(AclPolicy::isDefaultAllow)
                && above.stream().map(AclRuleService::grant).collect(Collectors.toSet()).equals(new HashSet<>(grants))
                && rules.findByResourceTypeAndResourceKey(resource.type(), resource.key()).stream().allMatch(AclPolicy::isDefaultAllow);
        return replace(resource, same ? List.of() : grants);
    }

    /** Replaces every member permission on the resource with {@code grants}; none means "follow the parent". */
    @Transactional
    public AclMatrixView replace(AclResourceRef resource, Collection<AclGrantRequest> grants) {
        var type = authorize(resource, AclPermission.MANAGE);
        var unique = new LinkedHashSet<>(grants);
        validate(type, unique);
        var all = rules.findByResourceTypeAndResourceKey(resource.type(), resource.key());
        var shown = shown(all, rows(all));
        var saved = ruleStore.replaceDefaultAllow(all, shown, unique.stream().map(grant ->
                AclPolicy.allow(resource.type(), resource.key(), grant.permission(), grant.subjectType(), grant.subjectKey()))
                .toList());
        auditRecorder.recordAdminAction(AuditAction.ACL_UPDATE, resource.toString(), changes(shown, saved));
        return view(resource, type);
    }

    /**
     * Gives the resource the permissions another one's table shows, without those of subjects that are gone; none when
     * that one follows its parent. Refused (400) when nothing is left of rules it does have: without any, the copy would
     * follow its parent and be open to more people.
     */
    @Transactional
    public void copy(AclResourceRef from, AclResourceRef to) {
        authorize(from, AclPermission.READ);
        var all = rules.findByResourceTypeAndResourceKey(from.type(), from.key());
        var grants = shown(all, rows(all)).stream()
                .map(AclRuleService::grant)
                .collect(Collectors.toCollection(ArrayList::new));
        grants.removeAll(aboutNobody(grants));
        if (grants.isEmpty() && !all.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "copy", NOTHING_TO_COPY);
        }
        replace(to, grants);
    }

    /**
     * The member with this nickname as a row to grant, for an administrator who may change the resource: refused (400)
     * when nobody has it, or they could not use a permission (blocked, withdrawn) or need none (the top administrator).
     */
    @Transactional(readOnly = true)
    public AclMatrixView.Row member(AclResourceRef resource, String nickname) {
        authorize(resource, AclPermission.MANAGE);
        var user = members.byNickname(nickname)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "nickname", MemberLookup.NOBODY));
        if (members.activeByUsername(user.getUsername()).filter(active -> active.getMemberLevel() > MemberLevels.VISITOR).isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", NOT_GRANTABLE);
        }
        var subject = AclSubject.user(user.getId());
        return row(List.of(), subject, subjects.find(subject.type()).orElseThrow().rows(List.of(subject.key())).get(subject.key()));
    }

    /** The resources (keys of one type) with rules of their own; the others follow their parent. */
    @Transactional(readOnly = true)
    public Set<String> keysWithOwnRules(String resourceType, Collection<String> resourceKeys) {
        return resourceKeys.isEmpty() ? Set.of() : Set.copyOf(rules.findKeysWithRules(resourceType, resourceKeys));
    }

    /** Drops every rule of a resource that is being deleted (by the module that owns it, in its transaction). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void forget(AclResourceRef resource) {
        ruleStore.deleteByResource(resource.type(), resource.key());
    }

    /** The table's rows per subject kind (key → label), in order: what each source shows given the keys with rules. */
    private Map<AclSubjectSource, Map<String, String>> rows(List<AclPolicy> all) {
        var rows = new LinkedHashMap<AclSubjectSource, Map<String, String>>();
        for (var source : subjects.all()) {
            rows.put(source, source.rows(all.stream().filter(rule -> rule.getSubjectType() == source.type()
                    && rule.isDefaultAllow()).map(AclPolicy::getSubjectKey).distinct().toList()));
        }
        return rows;
    }

    /**
     * The rules the table shows and replaces: ALLOW at the default priority about a subject that has a row. Others
     * (DENY, other priorities, a subject with no row such as a group code that no longer exists) are kept on save.
     */
    private static List<AclPolicy> shown(List<AclPolicy> all, Map<AclSubjectSource, Map<String, String>> rows) {
        return all.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> rows.entrySet().stream().anyMatch(kind ->
                kind.getKey().type() == rule.getSubjectType() && kind.getValue().containsKey(rule.getSubjectKey())))
                .toList();
    }

    /** The resource's kind, once the administrator may use its menu; only then whether the resource exists (404). */
    private AclResourceType authorize(AclResourceRef resource, AclPermission needed) {
        var type = resourceTypes.require(resource.type());
        adminMenuAccess.require(type.adminMenu(), needed);
        if (!type.exists(resource.key())) {
            throw AclResourceTypes.notFound();
        }
        return type;
    }

    /** Refuses (400) a permission the type does not have or a subject that does not exist; one query per kind. */
    private void validate(AclResourceType type, Collection<AclGrantRequest> grants) {
        for (var grant : grants) {
            if (!type.permissions().contains(grant.permission())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "grants", "이 대상에는 줄 수 없는 권한입니다: " + grant.permission());
            }
        }
        aboutNobody(grants).stream().findFirst().ifPresent(grant -> {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "grants",
                    "권한을 줄 수 없는 대상입니다: " + grant.subjectType() + " " + grant.subjectKey());
        });
    }

    /** The grants whose subject does not exist; one query per kind. */
    private List<AclGrantRequest> aboutNobody(Collection<AclGrantRequest> grants) {
        var existing = new EnumMap<AclSubjectType, Set<String>>(AclSubjectType.class);
        grants.stream().collect(Collectors.groupingBy(AclGrantRequest::subjectType,
                Collectors.mapping(AclGrantRequest::subjectKey, Collectors.toSet()))).forEach((kind, keys) ->
                existing.put(kind, subjects.find(kind).map(source -> source.existingKeys(keys)).orElse(Set.of())));
        return grants.stream().filter(grant -> !existing.get(grant.subjectType()).contains(grant.subjectKey())).toList();
    }

    private AclMatrixView view(AclResourceRef resource, AclResourceType type) {
        var all = rules.findByResourceTypeAndResourceKey(resource.type(), resource.key());
        var rowsByKind = rows(all);
        var shown = shown(all, rowsByKind);
        var children = family.below(resource);
        return new AclMatrixView(resource.type(), resource.key(), type.permissions(), rows(shown, rowsByKind),
                all.isEmpty(), all.size() - shown.size(), parentRows(resource), children.following(), children.separate());
    }

    /** The rows with a permission of what this one follows without rules of its own. */
    private List<AclMatrixView.Row> parentRows(AclResourceRef resource) {
        var all = family.above(resource);
        var rowsByKind = rows(all);
        return rows(shown(all, rowsByKind), rowsByKind).stream().filter(row -> !row.granted().isEmpty()).toList();
    }

    private static AclGrantRequest grant(AclPolicy rule) {
        return new AclGrantRequest(rule.getSubjectType(), rule.getSubjectKey(), rule.getAction());
    }

    private static List<AclMatrixView.Row> rows(List<AclPolicy> shown, Map<AclSubjectSource, Map<String, String>> rowsByKind) {
        var rows = new ArrayList<AclMatrixView.Row>();
        rowsByKind.forEach((source, labels) -> labels.forEach((key, label) -> rows.add(row(shown,
                new AclSubject(source.type(), key), source.type() == AclSubjectType.LEVEL ? AclLevelText.from(key, label) : label))));
        return List.copyOf(rows);
    }

    private static AclMatrixView.Row row(List<AclPolicy> current, AclSubject subject, String label) {
        var granted = EnumSet.noneOf(AclPermission.class);
        current.stream().filter(rule -> AclSubject.of(rule).equals(subject)).forEach(rule -> granted.add(rule.getAction()));
        return new AclMatrixView.Row(subject.type(), subject.key(), label, Set.copyOf(granted));
    }

    /** The audit detail: rules added and removed, as {@code SUBJECT_TYPE:key:PERMISSION}, sorted, each side capped. */
    static String changes(List<AclPolicy> before, List<AclPolicy> after) {
        var was = names(before);
        var now = names(after);
        var added = new TreeSet<>(now);
        added.removeAll(was);
        var removed = new TreeSet<>(was);
        removed.removeAll(now);
        return "added=" + list(added) + ", removed=" + list(removed);
    }

    private static Set<String> names(List<AclPolicy> rules) {
        return rules.stream().map(rule -> rule.getSubjectType() + ":" + rule.getSubjectKey() + ":" + rule.getAction())
                .collect(Collectors.toSet());
    }

    private static String list(Set<String> names) {
        if (names.isEmpty()) {
            return "-";
        }
        var shown = names.stream().limit(AUDITED_RULES).collect(Collectors.joining(";"));
        return names.size() > AUDITED_RULES ? shown + ";…(+" + (names.size() - AUDITED_RULES) + ")" : shown;
    }
}
