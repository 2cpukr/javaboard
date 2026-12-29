package com.javaboard.service.member;

/**
 * A name the site itself uses beside members' names (e.g. the comment bot's): no member may take a nickname that reads
 * the same ({@link MemberAccountRules}). A module reserves its name with one more bean.
 */
public interface ReservedName {

    String name();
}
