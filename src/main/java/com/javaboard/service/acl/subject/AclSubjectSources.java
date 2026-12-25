package com.javaboard.service.acl.subject;

import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.security.acl.AclSubject;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Every {@link AclSubjectSource} bean, in table order; startup fails when two answer for the same kind. */
@Component
public class AclSubjectSources {

    private final List<AclSubjectSource> sources;
    private final Set<AclSubjectType> types;

    public AclSubjectSources(List<AclSubjectSource> sources) {
        this.sources = List.copyOf(sources);
        var found = EnumSet.noneOf(AclSubjectType.class);
        for (var source : sources) {
            if (!found.add(source.type())) {
                throw new IllegalStateException("Two ACL subject sources for " + source.type());
            }
        }
        this.types = Set.copyOf(found);
    }

    /** In table order. */
    public List<AclSubjectSource> all() {
        return sources;
    }

    public Optional<AclSubjectSource> find(AclSubjectType type) {
        return sources.stream().filter(source -> source.type() == type).findFirst();
    }

    /** The kinds member resources can be granted to. */
    public Set<AclSubjectType> types() {
        return types;
    }

    /**
     * The members these subjects stand for, at most {@code most}: those named themselves before a group's (the kinds in
     * the opposite of table order, the narrowest first). Levels are nobody here ({@link AclSubjectSource#membersOf}).
     */
    public List<Long> membersOf(Collection<AclSubject> asked, int most) {
        var found = new LinkedHashSet<Long>();
        for (var source : sources.reversed()) {
            var keys = asked.stream().filter(subject -> subject.type() == source.type()).map(AclSubject::key).toList();
            if (!keys.isEmpty() && found.size() < most) {
                found.addAll(source.membersOf(keys, most));
            }
        }
        return found.stream().limit(most).toList();
    }

    /** Every subject the requester counts as, from every kind. */
    public Set<AclSubject> subjectsOf(Long activeMemberId) {
        var subjects = new HashSet<AclSubject>();
        sources.forEach(source -> subjects.addAll(source.subjectsOf(activeMemberId)));
        return Set.copyOf(subjects);
    }
}
