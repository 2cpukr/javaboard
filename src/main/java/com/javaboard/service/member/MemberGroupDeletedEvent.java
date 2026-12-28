package com.javaboard.service.member;

/**
 * A member group is being deleted (published inside the deleting transaction): other modules drop what names it by
 * code, which can be registered again later (e.g. permission rules about the group), or refuse while they need it (a
 * board's skin setting).
 */
public record MemberGroupDeletedEvent(Long id, String code) {
}
