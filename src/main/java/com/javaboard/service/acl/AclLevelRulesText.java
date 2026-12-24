package com.javaboard.service.acl;

import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** One resource's level rules as text ({@code READ:9:ALLOW:100,...}, the same rules always the same text), to keep and compare. */
final class AclLevelRulesText {

    private AclLevelRulesText() {
    }

    static String write(List<AclPolicy> rules) {
        return rules.stream().map(rule -> rule.getAction() + ":" + rule.getSubjectKey() + ":" + rule.getEffect() + ":"
                + rule.getPriority()).sorted().collect(Collectors.joining(","));
    }

    static List<AclPolicy> read(String text, AclResourceRef resource) {
        return Arrays.stream(text.split(",")).map(rule -> rule.split(":")).map(part -> new AclPolicy(resource.type(),
                resource.key(), AclPermission.valueOf(part[0]), AclSubjectType.LEVEL, part[1],
                AclEffect.valueOf(part[2]), Integer.valueOf(part[3]))).toList();
    }
}
