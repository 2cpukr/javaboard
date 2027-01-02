package com.javaboard.service.acl;

import com.javaboard.domain.security.AclPolicy;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** What is above and below a resource: the rules it follows while it has none, and the resources that follow it. */
@Component
class AclFamily {

    private final AclPolicyRepository rules;
    private final AclResourceTypes resourceTypes;
    private final AdminMenuAccess menus;

    AclFamily(AclPolicyRepository rules, AclResourceTypes resourceTypes, AdminMenuAccess menus) {
        this.menus = menus;
        this.rules = rules;
        this.resourceTypes = resourceTypes;
    }

    /** The rules of the nearest resource above that has any; none with nothing above. */
    List<AclPolicy> above(AclResourceRef resource) {
        var parent = resourceTypes.parentsOf(List.of(resource)).get(resource);
        for (int depth = 1; parent != null && depth < MemberAclService.MAX_DEPTH; depth++) {
            var all = rules.findByResourceTypeAndResourceKey(parent.type(), parent.key());
            if (!all.isEmpty()) {
                return all;
            }
            parent = resourceTypes.parentsOf(List.of(parent)).get(parent);
        }
        return List.of();
    }

    /**
     * The names of the resources right below, apart: those that follow it and those with rules of their own.
     * Only of kinds whose admin menu the administrator may read.
     */
    Children below(AclResourceRef resource) {
        var following = new ArrayList<String>();
        var separate = new ArrayList<String>();
        for (var type : resourceTypes.all()) {
            if (!menus.canRead(type.adminMenu())) {
                continue;
            }
            var children = type.entries().stream().filter(entry -> resource.equals(entry.parent())).toList();
            if (children.isEmpty()) {
                continue;
            }
            var own = Set.copyOf(rules.findKeysWithRules(type.type(),
                    children.stream().map(AclResourceEntry::key).collect(Collectors.toSet())));
            children.forEach(child -> (own.contains(child.key()) ? separate : following).add(child.name()));
        }
        return new Children(List.copyOf(following), List.copyOf(separate));
    }

    record Children(List<String> following, List<String> separate) {
    }
}
