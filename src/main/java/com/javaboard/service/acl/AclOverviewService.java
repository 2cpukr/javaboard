package com.javaboard.service.acl;

import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.acl.AclOverview;
import com.javaboard.dto.acl.AclOverview.Cell;
import com.javaboard.dto.acl.AclOverview.Row;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.security.acl.AclDecision;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.acl.subject.AclSubjectSources;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The permission overview (권한 관리, menu {@value #MENU}): every member resource whose kind lists its resources
 * ({@link AclResourceType#entries()}) and whose admin menu the administrator may read, parents before their children,
 * with the rules that apply to each (its own, or its parent's while it has none). Read only: changes go through the
 * same permission table as the owning screens ({@link AclRuleService}). Each row says where it differs from its parent
 * in what the page shows. With a subject chosen ({@link AclOverviewSubjects}), each cell says whether that subject may
 * ({@link AclDecision#deciding}) and, when not, who may. One rules query per kind.
 */
@Service
public class AclOverviewService {

    public static final String MENU = "acl";

    static final String KEEPERS_ONLY = "맡은 사람만";

    private final AclPolicyRepository rules;
    private final AclResourceTypes types;
    private final AclSubjectSources subjects;
    private final AdminMenuAccess menus;
    private final AclOverviewSubjects chosenSubjects;

    public AclOverviewService(AclPolicyRepository rules, AclResourceTypes types, AclSubjectSources subjects,
                              AdminMenuAccess menus, AclOverviewSubjects chosenSubjects) {
        this.rules = rules;
        this.types = types;
        this.subjects = subjects;
        this.menus = menus;
        this.chosenSubjects = chosenSubjects;
    }

    /** A resource of the overview with its kind. */
    private record Entry(AclResourceType type, AclResourceRef ref, AclResourceEntry entry) {
    }

    /**
     * @param choice {@code LEVEL:n} or {@code GROUP:code}, or blank
     * @param member a member's nickname (wins over {@code choice}), or blank
     */
    @Transactional(readOnly = true)
    public AclOverview overview(String choice, String member) {
        var entries = new LinkedHashMap<AclResourceRef, Entry>();
        for (var type : types.all()) {
            for (var entry : type.entries()) {
                var ref = new AclResourceRef(type.type(), entry.key());
                entries.put(ref, new Entry(type, ref, entry));
            }
        }
        var own = rulesOf(entries.values());
        var labels = subjectLabels(own.values().stream().flatMap(List::stream).toList());
        var chosen = chosenSubjects.choose(choice, member);
        var visible = entries.values().stream().filter(entry -> menus.canRead(entry.type().adminMenu())).toList();
        var permissions = visible.stream().flatMap(entry -> entry.type().permissions().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new)).stream().sorted().toList();
        var shown = visible.stream().map(Entry::ref).collect(Collectors.toSet());
        var rows = new ArrayList<Row>();
        for (var entry : ordered(visible, shown)) {
            var applying = applying(entry.ref(), entries, own);
            var parent = entry.entry().parent();
            var parentEntry = parent == null ? null : entries.get(parent);
            // Compared only with a parent the page shows: a difference from a row that is not there says nothing.
            var above = parentEntry == null || !shown.contains(parent) ? null : applying(parent, entries, own);
            var cells = permissions.stream().map(permission -> !entry.type().permissions().contains(permission)
                    ? Cell.NONE : cell(applying, above, permission, labels, chosen)).toList();
            var leftOut = above == null ? List.<String>of() : leftOut(above, applying, labels);
            rows.add(new Row(entry.ref().type(), entry.ref().key(), entry.entry().name(), entry.entry().open(),
                    depth(entry, entries), own.containsKey(entry.ref()),
                    above != null && leftOut.isEmpty() && cells.stream().noneMatch(Cell::differs),
                    parentEntry == null ? null : parent.key(),
                    parentEntry == null ? null : parentEntry.entry().name(),
                    cells, leftOut, menus.canManage(entry.type().adminMenu())));
        }
        return new AclOverview(permissions, List.copyOf(rows), chosen == null ? null : chosen.subject(),
                chosenSubjects.levels(), chosenSubjects.groups());
    }

    /** Parents before their children, each in its kind's order; one whose parent is not shown goes to the top. */
    private static List<Entry> ordered(List<Entry> visible, Set<AclResourceRef> shown) {
        var children = new HashMap<AclResourceRef, List<Entry>>();
        var top = new ArrayList<Entry>();
        for (var entry : visible) {
            var parent = entry.entry().parent();
            if (parent != null && shown.contains(parent)) {
                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(entry);
            } else {
                top.add(entry);
            }
        }
        var ordered = new ArrayList<Entry>();
        top.forEach(entry -> add(entry, children, ordered, 0));
        return ordered;
    }

    private static void add(Entry entry, Map<AclResourceRef, List<Entry>> children, List<Entry> ordered, int depth) {
        ordered.add(entry);
        if (depth < MemberAclService.MAX_DEPTH) {
            children.getOrDefault(entry.ref(), List.of()).forEach(child -> add(child, children, ordered, depth + 1));
        }
    }

    private static int depth(Entry entry, Map<AclResourceRef, Entry> entries) {
        int depth = 0;
        for (var parent = entry.entry().parent(); parent != null && entries.containsKey(parent)
                && depth < MemberAclService.MAX_DEPTH; parent = entries.get(parent).entry().parent()) {
            depth++;
        }
        return depth;
    }

    /** The rules that apply to a resource: its own, else its nearest parent's that has any (none at the top). */
    private static List<AclPolicy> applying(AclResourceRef ref, Map<AclResourceRef, Entry> entries,
                                            Map<AclResourceRef, List<AclPolicy>> own) {
        var current = ref;
        for (int depth = 0; current != null && depth < MemberAclService.MAX_DEPTH; depth++) {
            var found = own.get(current);
            if (found != null) {
                return found;
            }
            var entry = entries.get(current);
            current = entry == null ? null : entry.entry().parent();
        }
        return List.of();
    }

    /** Every rule of the listed resources, by resource; one query per kind. */
    private Map<AclResourceRef, List<AclPolicy>> rulesOf(Collection<Entry> entries) {
        var found = new HashMap<AclResourceRef, List<AclPolicy>>();
        entries.stream().collect(Collectors.groupingBy(entry -> entry.ref().type(),
                        Collectors.mapping(entry -> entry.ref().key(), Collectors.toSet())))
                .forEach((type, keys) -> rules.findByResourceTypeAndResourceKeyIn(type, keys).forEach(rule ->
                        found.computeIfAbsent(new AclResourceRef(rule.getResourceType(), rule.getResourceKey()),
                                key -> new ArrayList<>()).add(rule)));
        return found;
    }

    /** Each subject's name (level, group, member), from the subject sources; one call per kind. */
    private Map<AclSubject, String> subjectLabels(List<AclPolicy> all) {
        var labels = new HashMap<AclSubject, String>();
        for (var source : subjects.all()) {
            var keys = all.stream().filter(rule -> rule.getSubjectType() == source.type())
                    .map(AclPolicy::getSubjectKey).distinct().toList();
            source.rows(keys).forEach((key, label) -> labels.put(new AclSubject(source.type(), key), label));
        }
        return labels;
    }

    /** @param above the rules of the parent the row is compared with, or null for none */
    private static Cell cell(List<AclPolicy> applying, List<AclPolicy> above, AclPermission permission,
                             Map<AclSubject, String> labels, AclOverviewSubjects.Chosen chosen) {
        var who = who(applying, permission, labels);
        boolean differs = above != null && (!who.equals(who(above, permission, labels))
                || !exceptions(applying, permission).equals(exceptions(above, permission)));
        if (chosen == null || !chosen.subject().found()) {
            return new Cell(true, who, differs, null, null);
        }
        if (chosen.subject().everything()) {
            return new Cell(true, who, differs, true, "");
        }
        var deciding = AclDecision.deciding(rulesFor(applying, permission), chosen.counts());
        boolean allowed = deciding.filter(rule -> rule.getEffect() == AclEffect.ALLOW).isPresent();
        return new Cell(true, who, differs, allowed, allowed ? "" : deciding.map(rule -> "거부: " + name(rule, labels))
                .orElse(permission == AclPermission.MANAGE ? "" : who));
    }

    private static List<AclPolicy> rulesFor(List<AclPolicy> applying, AclPermission permission) {
        return applying.stream().filter(rule -> rule.getAction() == permission).toList();
    }

    /** What "예외 n" counts, to tell two different ones from each other. */
    private static Set<String> exceptions(List<AclPolicy> applying, AclPermission permission) {
        return rulesFor(applying, permission).stream().filter(rule -> !rule.isDefaultAllow())
                .map(rule -> AclSubject.of(rule) + " " + rule.getEffect() + " " + rule.getPriority())
                .collect(Collectors.toSet());
    }

    /** Who looks after the parent but not after the resource, whose own rules are the only ones looked at. */
    private static List<String> leftOut(List<AclPolicy> above, List<AclPolicy> applying, Map<AclSubject, String> labels) {
        var keepers = applying.stream().filter(AclOverviewService::namesKeeper).map(AclPolicy::getSubjectKey)
                .collect(Collectors.toSet());
        return above.stream().filter(AclOverviewService::namesKeeper).filter(rule -> !keepers.contains(rule.getSubjectKey()))
                .map(rule -> name(rule, labels)).toList();
    }

    private static String who(List<AclPolicy> applying, AclPermission permission, Map<AclSubject, String> labels) {
        var rules = rulesFor(applying, permission);
        if (permission == AclPermission.MANAGE) {
            return who(rules, labels);
        }
        // Who looks after it may do everything there: named under 맡은 사람 only, not in every column.
        var keepers = applying.stream().filter(AclOverviewService::namesKeeper).map(AclPolicy::getSubjectKey)
                .collect(Collectors.toSet());
        var others = rules.stream().filter(rule -> rule.getSubjectType() != AclSubjectType.USER || !rule.isDefaultAllow()
                || !keepers.contains(rule.getSubjectKey())).toList();
        return others.isEmpty() ? KEEPERS_ONLY : who(others, labels);
    }

    private static boolean namesKeeper(AclPolicy rule) {
        return rule.isDefaultAllow() && rule.getSubjectType() == AclSubjectType.USER && rule.getAction() == AclPermission.MANAGE;
    }

    /**
     * The subjects a permission is given to: the lowest level, then groups and members; other rules counted. Groups
     * are left out where every member may already (they only count for members of level 2 and above).
     */
    private static String who(List<AclPolicy> rules, Map<AclSubject, String> labels) {
        var names = new ArrayList<String>();
        var lowest = rules.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> rule.getSubjectType() == AclSubjectType.LEVEL)
                .min(Comparator.comparingInt(rule -> AclLevelText.number(rule.getSubjectKey())));
        lowest.ifPresent(rule -> names.add(name(rule, labels)));
        boolean everyMember = lowest.filter(rule -> AclLevelText.number(rule.getSubjectKey()) <= MemberLevels.NEW_MEMBER).isPresent();
        rules.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> rule.getSubjectType() != AclSubjectType.LEVEL)
                .filter(rule -> !everyMember || rule.getSubjectType() != AclSubjectType.GROUP)
                .map(rule -> name(rule, labels)).forEach(names::add);
        long others = rules.stream().filter(rule -> !rule.isDefaultAllow()).count();
        if (others > 0) {
            names.add("예외 " + others);
        }
        return String.join(", ", names);
    }

    /** {@link AclLevelText#from} for a level, the group's name, the member's nickname. */
    private static String name(AclPolicy rule, Map<AclSubject, String> labels) {
        var label = labels.getOrDefault(AclSubject.of(rule), rule.getSubjectKey());
        return rule.getSubjectType() == AclSubjectType.LEVEL ? AclLevelText.from(rule.getSubjectKey(), label) : label;
    }
}
