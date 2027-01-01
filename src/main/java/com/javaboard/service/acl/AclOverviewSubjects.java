package com.javaboard.service.acl;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.acl.AclOverview.Choice;
import com.javaboard.dto.acl.AclOverview.Subject;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.service.acl.subject.AclSubjectSources;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Whom the permission overview ({@link AclOverviewService}) is asked about: a level, a member group (as a level-2
 * member in it) or a member by nickname (as they are signed in). A top administrator may do everything on every board,
 * whatever its rules.
 */
@Component
class AclOverviewSubjects {

    private static final String LEVEL = "LEVEL:";
    private static final String GROUP = "GROUP:";

    private final AclSubjectSources subjects;
    private final MemberAclService memberAcl;
    private final MemberLookup members;
    private final AdminAccounts admins;

    AclOverviewSubjects(AclSubjectSources subjects, MemberAclService memberAcl, MemberLookup members, AdminAccounts admins) {
        this.subjects = subjects;
        this.memberAcl = memberAcl;
        this.members = members;
        this.admins = admins;
    }

    /** A chosen subject and who it counts as (nobody when it was not found, or may do everything anyway). */
    record Chosen(Subject subject, Set<AclSubject> counts) {
    }

    List<Choice> levels() {
        return choices(AclSubjectType.LEVEL, LEVEL);
    }

    List<Choice> groups() {
        return choices(AclSubjectType.GROUP, GROUP);
    }

    /** The subject asked for; null when none is asked for. A nickname wins over the choice. */
    Chosen choose(String choice, String member) {
        var typed = member == null ? "" : member.strip();
        var option = choice == null ? "" : choice.strip();
        if (!typed.isEmpty()) {
            return members.byNickname(typed).map(user -> member(typed, user))
                    .orElseGet(() -> missing("", typed, MemberLookup.NOBODY));
        }
        if (option.startsWith(LEVEL)) {
            int level = AclLevelText.number(option.substring(LEVEL.length()));
            return label(levels(), option).map(name -> new Chosen(new Subject(option, "", name, "", false, null),
                            IntStream.rangeClosed(MemberLevels.VISITOR, level).mapToObj(AclSubject::level)
                                    .collect(Collectors.toSet())))
                    .orElseGet(() -> missing(option, "", "없는 레벨입니다."));
        }
        if (option.startsWith(GROUP)) {
            return label(groups(), option).map(name -> new Chosen(new Subject(option, "", name,
                            "Lv " + MemberLevels.NEW_MEMBER + " 회원일 때", false, null),
                            Set.of(AclSubject.level(MemberLevels.VISITOR), AclSubject.level(MemberLevels.NEW_MEMBER),
                                    AclSubject.group(option.substring(GROUP.length())))))
                    .orElseGet(() -> missing(option, "", "없는 회원그룹입니다."));
        }
        return null;
    }

    private Chosen member(String nickname, User user) {
        if (admins.isSuperAdmin(user.getId())) {
            return new Chosen(new Subject("", nickname, nickname, "최고 관리자", true, null), Set.of());
        }
        var counts = memberAcl.subjectsOfMember(user.getId());
        return new Chosen(new Subject("", nickname, nickname, describe(counts), false, null), counts);
    }

    /** {@code Lv 2, 판매자 회원}: the level and the groups the member counts as. */
    private String describe(Set<AclSubject> counts) {
        var words = new ArrayList<String>();
        counts.stream().filter(subject -> subject.type() == AclSubjectType.LEVEL)
                .mapToInt(subject -> AclLevelText.number(subject.key())).max()
                .ifPresent(level -> label(levels(), LEVEL + level).ifPresent(words::add));
        groups().stream().filter(group -> counts.contains(AclSubject.group(group.value().substring(GROUP.length()))))
                .map(Choice::label).forEach(words::add);
        return String.join(", ", words);
    }

    private static Chosen missing(String choice, String member, String error) {
        return new Chosen(new Subject(choice, member, null, "", false, error), null);
    }

    private static Optional<String> label(List<Choice> choices, String value) {
        return choices.stream().filter(choice -> choice.value().equals(value)).map(Choice::label).findFirst();
    }

    private List<Choice> choices(AclSubjectType type, String prefix) {
        return subjects.find(type).map(source -> source.rows(List.of()).entrySet().stream()
                .map(row -> new Choice(prefix + row.getKey(), type == AclSubjectType.LEVEL
                        ? AclLevelText.name(row.getKey(), row.getValue()) : row.getValue())).toList()).orElse(List.of());
    }
}
