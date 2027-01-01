package com.javaboard.dto.audit;

/**
 * One row of an audit log screen (any of the audit tables).
 *
 * @param username      acting account (a purged member's alias, {@code 삭제된 회원$…}), or {@code null} for refused
 *                      requests (which never record an account), and the server's own actions
 * @param named         whether {@code username} is masked and "개인정보 보기" would show it
 * @param target        what the action went to, shown under it (an endpoint, a post or comment), or {@code null}
 * @param success       outcome for sign-ins and refused requests, {@code null} where every row is a done change
 * @param failureReason reason code for a refused attempt (e.g. BAD_CREDENTIALS), otherwise {@code null}
 * @param createdAt     creation time formatted as {@code yyyy-MM-dd HH:mm:ss} in the service time zone
 */
public record AuditLogView(Long id, String username, boolean named, String action, String target, String ipAddress, Boolean success,
                           String failureReason, String createdAt) {
}
