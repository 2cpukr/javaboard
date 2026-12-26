package com.javaboard.service.acl;

import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.acl.AclOverview;
import com.javaboard.dto.acl.AclOverview.Cell;
import com.javaboard.dto.acl.AclOverview.Choice;
import com.javaboard.dto.acl.AclOverview.Row;
import com.javaboard.dto.acl.AclOverview.Subject;
import com.javaboard.service.member.MemberLookup;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The permission overview (권한 관리, menu {@value #MENU}): every member resource whose kind lists its resources
 * ({@link AclResourceType#entries()}) and whose admin menu the administrator may read, parents before their children,
 * with the rules that apply to each (its own, or its parent's while it has none). Read only: changes go through the
 * same permission table as the owning screens ({@link AclRuleService}). With a subject chosen — a member, a member
 * group (as a level-2 member in it) or a level — each cell says whether that subject may and which rule decides
 * ({@link AclDecision#deciding}). One rules query per kind.
 */
@Service
public class AclOverviewService {

    public static final String MENU = "acl";

    static final String NO_RULE = "규칙 없음";
    static final String KEEPERS_ONLY = "맡은 사람만";
    private static final String LEVEL = "LEVEL:";
    private static final String GROUP = "GROUP:";

    private final AclPolicyRepository rules;
    private final AclResourceTypes types;
    private final AclSubjectSources subjects;
    private final AdminMenuAccess menus;
    private final MemberAclService memberAcl;
    private final MemberLookup members;

    public AclOverviewService(AclPolicyRepository rules, AclResourceTypes types, AclSubjectSources subjects,
                              AdminMenuAccess menus, MemberAclService memberAcl, MemberLookup members) {
        this.rules = rules;
        this.types = types;
        this.subjects = subjects;
        this.menus = menus;
        this.memberAcl = memberAcl;
        this.members = members;
    }

    /** A resource of the overview with its kind. */
    private record Entry(AclResourceType type, AclResourceRef ref, AclResourceEntry entry) {
    }

    /** A chosen subject: who it counts as, or why not. */
    private record Chosen(Subject subject, Set<AclSubject> counts) {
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
        var chosen = choose(choice, member);
        var visible = entries.values().stream().filter(entry -> menus.canRead(entry.type().adminMenu())).toList();
        var permissions = visible.stream().flatMap(entry -> entry.type().permissions().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new)).stream().sorted().toList();
        var rows = new ArrayList<Row>();
        for (var entry : ordered(visible)) {
            var applying = applying(entry.ref(), entries, own);
            var parent = entry.entry().parent();
            var parentEntry = parent == null ? null : entries.get(parent);
            rows.add(new Row(entry.ref().type(), entry.ref().key(), entry.type().label(), entry.entry().name(),
                    depth(entry, entries), own.containsKey(entry.ref()),
                    parentEntry == null ? null : parent.type(), parentEntry == null ? null : parent.key(),
                    parentEntry == null ? null : parentEntry.entry().name(),
                    permissions.stream().map(permission -> !entry.type().permissions().contains(permission) ? Cell.NONE
                            : cell(applying, permission, labels, chosen)).toList(), menus.canManage(entry.type().adminMenu())));
        }
        return new AclOverview(permissions, List.copyOf(rows), chosen == null ? null : chosen.subject(),
                choices(AclSubjectType.LEVEL, LEVEL), choices(AclSubjectType.GROUP, GROUP));
    }

    /** Parents before their children, each in its kind's order; one whose parent is not shown goes to the top. */
    private static List<Entry> ordered(List<Entry> visible) {
        var shown = visible.stream().map(Entry::ref).collect(Collectors.toSet());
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

    private Cell cell(List<AclPolicy> applying, AclPermission permission, Map<AclSubject, String> labels, Chosen chosen) {
        var rules = applying.stream().filter(rule -> rule.getAction() == permission).toList();
        if (chosen != null && chosen.counts() != null) {
            var deciding = AclDecision.deciding(rules, chosen.counts());
            return new Cell(true, "", deciding.map(rule -> rule.getEffect() == AclEffect.ALLOW).orElse(false),
                    deciding.map(rule -> (rule.getEffect() == AclEffect.DENY ? "거부: " : "") + name(rule, labels))
                            .orElse(NO_RULE));
        }
        if (permission == AclPermission.MANAGE) {
            return new Cell(true, who(rules, labels), null, null);
        }
        // Who looks after it may do everything there: named under 관리 only, not in every column.
        var keepers = applying.stream().filter(AclOverviewService::namesKeeper).map(AclPolicy::getSubjectKey)
                .collect(Collectors.toSet());
        var others = rules.stream().filter(rule -> rule.getSubjectType() != AclSubjectType.USER || !rule.isDefaultAllow()
                || !keepers.contains(rule.getSubjectKey())).toList();
        return new Cell(true, others.isEmpty() && !rules.isEmpty() ? KEEPERS_ONLY : who(others, labels), null, null);
    }

    private static boolean namesKeeper(AclPolicy rule) {
        return rule.isDefaultAllow() && rule.getSubjectType() == AclSubjectType.USER && rule.getAction() == AclPermission.MANAGE;
    }

    /** The subjects a permission is given to: the lowest level, then groups and members; other rules counted. */
    private static String who(List<AclPolicy> rules, Map<AclSubject, String> labels) {
        var names = new ArrayList<String>();
        rules.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> rule.getSubjectType() == AclSubjectType.LEVEL)
                .min((a, b) -> Integer.compare(level(a.getSubjectKey()), level(b.getSubjectKey())))
                .ifPresent(rule -> names.add(name(rule, labels)));
        rules.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> rule.getSubjectType() != AclSubjectType.LEVEL)
                .map(rule -> name(rule, labels)).forEach(names::add);
        long others = rules.stream().filter(rule -> !rule.isDefaultAllow()).count();
        if (others > 0) {
            names.add("예외 " + others);
        }
        return String.join(", ", names);
    }

    /** {@link AclLevelText#brief} for a level, the group's name, the member's nickname. */
    private static String name(AclPolicy rule, Map<AclSubject, String> labels) {
        var label = labels.getOrDefault(AclSubject.of(rule), rule.getSubjectKey());
        return rule.getSubjectType() == AclSubjectType.LEVEL ? AclLevelText.brief(rule.getSubjectKey(), label) : label;
    }

    private static int level(String key) {
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException exception) {
            return Integer.MAX_VALUE;
        }
    }

    private List<Choice> choices(AclSubjectType type, String prefix) {
        return subjects.find(type).map(source -> source.rows(List.of()).entrySet().stream()
                .map(row -> new Choice(prefix + row.getKey(), type == AclSubjectType.LEVEL
                        ? row.getKey() + " " + row.getValue() : row.getValue())).toList()).orElse(List.of());
    }

    /** The subject asked for, with who it counts as; null when none is asked for. */
    private Chosen choose(String choice, String member) {
        var typed = member == null ? "" : member.strip();
        var option = choice == null ? "" : choice.strip();
        if (!typed.isEmpty()) {
            return members.byNickname(typed)
                    .map(user -> new Chosen(new Subject("", typed, typed, null), memberAcl.subjectsOfMember(user.getId())))
                    .orElseGet(() -> new Chosen(new Subject("", typed, null, MemberLookup.NOBODY), null));
        }
        if (option.startsWith(LEVEL)) {
            int level = level(option.substring(LEVEL.length()));
            var label = choices(AclSubjectType.LEVEL, LEVEL).stream().filter(row -> row.value().equals(option))
                    .map(Choice::label).findFirst();
            return label.map(name -> new Chosen(new Subject(option, "", "레벨 " + name, null),
                            IntStream.rangeClosed(MemberLevels.VISITOR, level).mapToObj(AclSubject::level)
                                    .collect(Collectors.toSet())))
                    .orElseGet(() -> new Chosen(new Subject(option, "", null, "없는 레벨입니다."), null));
        }
        if (option.startsWith(GROUP)) {
            var code = option.substring(GROUP.length());
            var label = choices(AclSubjectType.GROUP, GROUP).stream().filter(row -> row.value().equals(option))
                    .map(Choice::label).findFirst();
            return label.map(name -> new Chosen(new Subject(option, "", name, null),
                            Set.of(AclSubject.level(MemberLevels.VISITOR), AclSubject.level(MemberLevels.NEW_MEMBER),
                                    AclSubject.group(code))))
                    .orElseGet(() -> new Chosen(new Subject(option, "", null, "없는 회원그룹입니다."), null));
        }
        return null;
    }
}
