package com.javaboard.service.system;

/**
 * Where an administrator looks into an admin alert.
 *
 * @param kind      the alert's kind
 * @param keyPrefix what the alert's key starts with, "" for every alert of the kind (the longest match wins)
 * @param menu      the admin menu the page belongs to: administrators who may not open it get no link
 * @param path      the page
 * @param label     the link's words ("오류 기록 보기")
 */
public record AdminAlertLink(String kind, String keyPrefix, String menu, String path, String label) {

    /** For every alert of the kind. */
    public AdminAlertLink(String kind, String menu, String path, String label) {
        this(kind, "", menu, path, label);
    }
}
