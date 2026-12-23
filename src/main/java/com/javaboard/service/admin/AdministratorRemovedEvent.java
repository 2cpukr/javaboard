package com.javaboard.service.admin;

/**
 * An administrator was deleted, or a member dismissed as one, in this transaction: a module that gave them something to
 * look after takes it back.
 */
public record AdministratorRemovedEvent(Long userId) {
}
