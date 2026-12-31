package com.javaboard.service.member;

import com.javaboard.dto.member.MemberGroupView;

import java.util.Optional;

/**
 * Where a member's group leads: a site's page about one of its groups (its rules, how to join). The group's name in the
 * profile card and over 내 정보 is then a link to it; without one it stays plain text.
 */
public interface MemberGroupPage {

    /** The page's address, e.g. {@code /seller}, empty for a group of no concern. Called on every page a member of a group opens, so without a query of its own. */
    Optional<String> path(MemberGroupView group);
}
