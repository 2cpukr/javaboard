package com.javaboard.service.acl;

import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The permission rules ({@code acl_policies}) of member resources as {@link MemberAclService} reads them, kept in
 * server memory per resource for {@code javaboard.acl.rules-cache-ttl} (60 s; 0: read every time), because every page
 * asks them several times (load test: 4~5 rule queries per request). Every change of rules goes through here
 * ({@link #replaceDefaultAllow}, {@link #deleteBySubject}, {@link #deleteByResource}; {@code AclRuleWritesTest}), and
 * forgets what is kept at once and again when its transaction ends, so this server answers with the new rules right
 * away. Another server keeps its copy until the time runs out; rules changed in the database by hand show after that
 * time too.
 */
@Component
public class AclRuleStore {

    private static final int MAX_RESOURCES = 20_000;

    private final AclPolicyRepository rules;
    private final RecentCache<AclResourceRef, List<AclPolicy>> kept;
    private final boolean keeps;

    public AclRuleStore(AclPolicyRepository rules, @Value("${javaboard.acl.rules-cache-ttl:60s}") Duration ttl) {
        this.rules = rules;
        this.keeps = !ttl.isZero() && !ttl.isNegative();
        this.kept = new RecentCache<>(MAX_RESOURCES, keeps ? ttl : Duration.ofSeconds(1));
    }

    /** Every rule on the resources, by resource (resources without rules left out); one query per kind not kept. */
    public Map<AclResourceRef, List<AclPolicy>> rulesOn(Collection<AclResourceRef> resources) {
        var found = new HashMap<AclResourceRef, List<AclPolicy>>();
        var missing = new HashMap<String, java.util.Set<String>>();
        for (var resource : resources) {
            var rulesOfResource = keeps ? kept.get(resource) : java.util.Optional.<List<AclPolicy>>empty();
            if (rulesOfResource.isPresent()) {
                found.put(resource, rulesOfResource.get());
            } else {
                missing.computeIfAbsent(resource.type(), type -> new java.util.HashSet<>()).add(resource.key());
            }
        }
        missing.forEach((type, keys) -> {
            var read = rules.findByResourceTypeAndResourceKeyIn(type, keys).stream()
                    .collect(Collectors.groupingBy(AclPolicy::getResourceKey));
            for (var key : keys) {
                var rulesOfResource = List.copyOf(read.getOrDefault(key, List.of()));
                if (keeps) {
                    kept.put(new AclResourceRef(type, key), rulesOfResource); // none kept too: inherits its parent's
                }
                found.put(new AclResourceRef(type, key), rulesOfResource);
            }
        });
        found.values().removeIf(List::isEmpty);
        return found;
    }

    /** The rules on one resource; empty when it has none. */
    public List<AclPolicy> rulesOf(AclResourceRef resource) {
        return rulesOn(List.of(resource)).getOrDefault(resource, List.of());
    }

    /** {@link AclPolicyRepository#replaceDefaultAllow(List, List, List)}, then forgets the kept rules. */
    public List<AclPolicy> replaceDefaultAllow(List<AclPolicy> current, List<AclPolicy> replaced, List<AclPolicy> wanted) {
        changed();
        return rules.replaceDefaultAllow(current, replaced, wanted);
    }

    /** {@link AclPolicyRepository#replaceDefaultAllow(List, List)}, then forgets the kept rules. */
    public List<AclPolicy> replaceDefaultAllow(List<AclPolicy> current, List<AclPolicy> wanted) {
        changed();
        return rules.replaceDefaultAllow(current, wanted);
    }

    /** Removes every rule about a subject that is gone (a purged member, a deleted group or administrator). */
    public void deleteBySubject(AclSubjectType subjectType, String subjectKey) {
        changed();
        rules.deleteBySubject(subjectType, subjectKey);
    }

    /** Removes every rule on a resource that is gone. */
    public void deleteByResource(String resourceType, String resourceKey) {
        changed();
        rules.deleteByResource(resourceType, resourceKey);
    }

    /**
     * Forgets every kept rule now and when the transaction ends, so nobody keeps the old rules read while it was
     * still running.
     */
    private void changed() {
        kept.removeIf(resource -> true);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    kept.removeIf(resource -> true);
                }
            });
        }
    }
}
