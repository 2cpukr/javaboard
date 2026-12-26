package com.javaboard.service.system;

/**
 * Where an administrator looks into an admin alert.
 *
 * @param kind      the alert's kind
 * @param keyPrefix what the alert's key starts with, "" for every alert of the kind (the longest match wins)
 * @param menu      the admin menu the page belongs to: administrators who may not open it get no link
 * @param path      the page; {@link #ID} in it is the alert's id, for a page that shows what caused the alert
 * @param label     the link's words ("오류 기록 보기")
 */
public record AdminAlertLink(String kind, String keyPrefix, String menu, String path, String label) {

    /** Stands for the alert's id in {@link #path}. */
    public static final String ID = "{id}";

    /** For every alert of the kind. */
    public AdminAlertLink(String kind, String menu, String path, String label) {
        this(kind, "", menu, path, label);
    }

    /** This link for the alert {@code id}. */
    AdminAlertLink about(Long id) {
        return new AdminAlertLink(kind, keyPrefix, menu, path.replace(ID, String.valueOf(id)), label);
    }
}
