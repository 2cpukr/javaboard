package com.javaboard.dto.acl;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;

import java.util.List;
import java.util.Set;

/**
 * The permissions of one member resource as a table for checkboxes: one row per subject (everyone, all members,
 * each member group, and members with rules of their own), one column per permission of the resource type.
 * {@code inherited} is true while the resource has no rules of its own and follows its parent; once it has any,
 * an unchecked permission is denied. {@code hiddenRules} counts the rules the table does not show (DENY, other
 * priorities), which saving keeps. {@code parentRows} are the rows of what it follows, or would follow without rules of
 * its own (only those with a permission; empty with nothing above it): the table starts from them while inherited.
 * {@code following} and {@code separate} name the resources right below: the ones a change here changes too, and the ones
 * with rules of their own, which stay.
 */
public record AclMatrixView(String resourceType, String resourceKey, List<AclPermission> permissions,
                            List<Row> rows, boolean inherited, int hiddenRules, List<Row> parentRows,
                            List<String> following, List<String> separate) {

    public record Row(AclSubjectType subjectType, String subjectKey, String label, Set<AclPermission> granted) {
    }
}
