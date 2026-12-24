package com.javaboard.service.acl;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.level.MemberLevelUsage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Permission rules (boards, board groups...) for a level above the asked highest level: one use per resource and
 * level. A moved rule that meets one already at its new level becomes one rule with it; DENY stays when they differ,
 * so lowering never opens what a rule closed.
 */
@Component
class AclLevelUsage implements MemberLevelUsage {

    private final AclPolicyRepository rules;
    private final AclRuleStore ruleStore;
    private final AclResourceTypes resourceTypes;
    private final AuditRecorder auditRecorder;

    AclLevelUsage(AclPolicyRepository rules, AclRuleStore ruleStore, AclResourceTypes resourceTypes,
                  AuditRecorder auditRecorder) {
        this.rules = rules;
        this.ruleStore = ruleStore;
        this.resourceTypes = resourceTypes;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public List<Use> above(int highest) {
        var found = rules.findBySubjectType(AclSubjectType.LEVEL).stream()
                .filter(rule -> level(rule) > highest).collect(Collectors.groupingBy(AclLevelUsage::keyOf));
        if (found.isEmpty()) {
            return List.of();
        }
        var names = names();
        return found.entrySet().stream().map(entry -> use(entry.getKey(), entry.getValue(), names))
                .sorted(Comparator.comparing(Use::label).thenComparing(Use::level)).toList();
    }

    private Use use(String key, List<AclPolicy> found, Map<AclResourceRef, String> names) {
        var resource = resourceOf(found.getFirst());
        var actions = found.stream().sorted(Comparator.comparing(AclPolicy::getAction))
                .map(rule -> rule.getAction().label() + (rule.getEffect() == AclEffect.DENY ? " 거부" : ""))
                .collect(Collectors.joining(", "));
        var type = resourceTypes.find(resource.type());
        return new Use(key, type.map(AclResourceType::adminMenu).orElse(AclOverviewService.MENU),
                names.getOrDefault(resource, resource.key()) + " " + type.map(AclResourceType::label).orElse(resource.type())
                        + " · " + actions, null, level(found.getFirst()), 0);
    }

    /** What administrators call each resource; one query per kind. */
    private Map<AclResourceRef, String> names() {
        var names = new HashMap<AclResourceRef, String>();
        resourceTypes.all().forEach(type -> type.entries().forEach(entry ->
                names.put(new AclResourceRef(type.type(), entry.key()), entry.name())));
        return names;
    }

    @Override
    public void move(List<Use> uses, Map<String, Integer> levels) {
        rules.findBySubjectType(AclSubjectType.LEVEL).stream()
                .collect(Collectors.groupingBy(AclLevelUsage::resourceOf))
                .forEach((resource, current) -> moveOn(resource, current, levels));
    }

    private void moveOn(AclResourceRef resource, List<AclPolicy> current, Map<String, Integer> levels) {
        var leaving = current.stream().filter(rule -> levels.containsKey(keyOf(rule))).toList();
        if (leaving.isEmpty()) {
            return;
        }
        var replaced = new ArrayList<>(leaving);
        var wanted = new ArrayList<AclPolicy>();
        leaving.stream().map(rule -> at(rule, levels.get(keyOf(rule))))
                .sorted(Comparator.comparing(rule -> rule.getEffect() != AclEffect.DENY)).forEach(moved -> {
                    if (wanted.stream().noneMatch(moved::sameRuleAs)) {
                        wanted.add(moved);
                    }
                });
        current.stream().filter(rule -> rule.getEffect() != AclEffect.DENY && wanted.stream()
                .anyMatch(moved -> moved.getEffect() == AclEffect.DENY && moved.sameRuleAs(rule))).forEach(replaced::add);
        var saved = ruleStore.replaceDefaultAllow(current, replaced, wanted);
        auditRecorder.recordAdminAction(AuditAction.ACL_UPDATE, resource.toString(),
                AclRuleService.changes(replaced, saved));
    }

    private static AclPolicy at(AclPolicy rule, int level) {
        return new AclPolicy(rule.getResourceType(), rule.getResourceKey(), rule.getAction(), AclSubjectType.LEVEL,
                String.valueOf(level), rule.getEffect(), rule.getPriority());
    }

    private static AclResourceRef resourceOf(AclPolicy rule) {
        return new AclResourceRef(rule.getResourceType(), rule.getResourceKey());
    }

    private static String keyOf(AclPolicy rule) {
        return "rule:" + rule.getResourceType() + ":" + rule.getResourceKey() + ":" + rule.getSubjectKey();
    }

    private static int level(AclPolicy rule) {
        try {
            return Integer.parseInt(rule.getSubjectKey());
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
