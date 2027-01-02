package com.javaboard.domain.audit;

/**
 * Values of the {@code action} column of the audit tables; {@link #kind()} says which table. Administrator actions
 * carry the endpoint they are recorded for and the type of record they change; security events are recorded with
 * the path of the request that caused them.
 * Add a constant here (with a badge color in {@code AuditActionBadges} and a name in {@code audit-names/core.txt}) for each new audited action.
 */
public enum AuditAction implements AuditActionType {

    /** A successful form sign-in of a member. */
    LOGIN_SUCCESS(AuditLogKind.SECURITY, "POST", "/login", null),
    /** A successful form sign-in of an administrator, on the admin sign-in page. */
    ADMIN_LOGIN_SUCCESS(AuditLogKind.SECURITY, "POST", "/admin/login", null),
    /** A successful sign-in through an SNS provider (detail: {@code provider=<id>}). */
    SOCIAL_LOGIN_SUCCESS(AuditLogKind.SECURITY, "GET", "/login/oauth2/code/{provider}", null),
    /** A refused sign-in (form or HTTP Basic). */
    LOGIN_FAILURE(AuditLogKind.SECURITY, null, null, null),
    /** A request refused for missing sign-in or rights. */
    ACCESS_DENIED(AuditLogKind.SECURITY, null, null, null),
    /** A Cloudflare Turnstile check that Cloudflare refused (the visitor is asked again). */
    TURNSTILE_FAILURE(AuditLogKind.SECURITY, "POST", "/challenge", null),
    /** A Cloudflare Turnstile check Cloudflare could not answer; the visitor was let through. */
    TURNSTILE_UNAVAILABLE(AuditLogKind.SECURITY, "POST", "/challenge", null),
    /** A marketing mailing's page or unsubscribe button asked for with a token that mailing never made (path without the token). */
    MARKETING_LINK_REFUSED(AuditLogKind.SECURITY, "GET", "/marketing/{id}/{token}", null),

    SITE_SETTING_UPDATE("PUT", "/api/admin/settings", "SITE_SETTING"),
    /** A super administrator downloaded the settings file; detail {@code settings=<count>} and the other parts in it. */
    SITE_SETTING_FILE_DOWNLOAD("GET", "/api/admin/settings-file", "SITE_SETTING"),
    /** The groups of the settings screen arranged as in an uploaded settings file; no target. */
    SITE_SETTING_ARRANGE("PUT", "/api/admin/settings-file", "SITE_SETTING"),
    SITE_SETTING_PLACE("PATCH", "/api/admin/settings/{key}/place", "SITE_SETTING"),
    /** A policy document's draft saved (seen only by administrators); target the document id. */
    POLICY_DRAFT_SAVE("PUT", "/api/admin/policies/{id}", "POLICY"),
    /** A policy document's draft published; detail {@code effective=now} or {@code effective=<yyyy-MM-dd>}. */
    POLICY_PUBLISH("POST", "/api/admin/policies/{id}/publish", "POLICY"),
    /** A typo fixed in a policy document's official text (same version and day; the text before is not kept). */
    POLICY_TYPO_FIX("POST", "/api/admin/policies/{id}/typo", "POLICY"),
    /** A policy document's scheduled version taken back before its day. */
    POLICY_SCHEDULE_CANCEL("DELETE", "/api/admin/policies/{id}/scheduled", "POLICY"),
    /** An earlier version of a policy document deleted; detail {@code version=<id>}. */
    POLICY_VERSION_DELETE("DELETE", "/api/admin/policies/{id}/versions/{versionId}", "POLICY"),
    SITE_SETTING_GROUP_CREATE("POST", "/api/admin/settings/groups", "SITE_SETTING_GROUP"),
    SITE_SETTING_GROUP_UPDATE("PATCH", "/api/admin/settings/groups/{id}", "SITE_SETTING_GROUP"),
    SITE_SETTING_GROUP_DELETE("DELETE", "/api/admin/settings/groups/{id}", "SITE_SETTING_GROUP"),
    ADMIN_MENU_PLACE("PATCH", "/api/admin/menus/{key}/place", "ADMIN_MENU"),
    /** A menu hidden from the sidebar or shown again; detail {@code hidden=<true|false>}. */
    ADMIN_MENU_HIDE("PUT", "/api/admin/menus/{key}/hidden", "ADMIN_MENU"),
    /** Every group and menu put back as on a new site; no target. */
    ADMIN_MENU_RESET("POST", "/api/admin/menus/reset", "ADMIN_MENU"),
    /** The admin sidebar arranged as in an uploaded settings file; no target. */
    ADMIN_MENU_ARRANGE("PUT", "/api/admin/settings-file", "ADMIN_MENU"),
    ADMIN_MENU_GROUP_CREATE("POST", "/api/admin/menus/groups", "ADMIN_MENU_GROUP"),
    ADMIN_MENU_GROUP_UPDATE("PATCH", "/api/admin/menus/groups/{id}", "ADMIN_MENU_GROUP"),
    ADMIN_MENU_GROUP_DELETE("DELETE", "/api/admin/menus/groups/{id}", "ADMIN_MENU_GROUP"),

    ADMIN_USER_CREATE("POST", "/api/admin/users", "ADMIN_USER"),
    ADMIN_USER_UPDATE("PUT", "/api/admin/users/{id}", "ADMIN_USER"),
    ADMIN_USER_DELETE("DELETE", "/api/admin/users/{id}", "ADMIN_USER"),
    ADMIN_USER_APPOINT("POST", "/api/admin/users/appoint", "ADMIN_USER"),
    ADMIN_USER_DISMISS("DELETE", "/api/admin/users/{id}", "ADMIN_USER"),
    /** Detail {@code role=<ADMIN|SUPER_ADMIN>, active=<true|false>}. */
    ADMIN_USER_STANDING("PUT", "/api/admin/users/{id}/standing", "ADMIN_USER"),

    /** A 사이트 모음 made, given to a manager (detail {@code manager=<user id>|none}), deleted. */
    SITE_COLLECTION_CREATE("POST", "/api/admin/site-collections", "SITE_COLLECTION"),
    SITE_COLLECTION_ASSIGN("PUT", "/api/admin/site-collections/{id}/manager", "SITE_COLLECTION"),
    SITE_COLLECTION_DELETE("DELETE", "/api/admin/site-collections/{id}", "SITE_COLLECTION"),
    /** A 사이트 모음 changed by a super administrator; the detail says what, not the text. */
    SITE_COLLECTION_UPDATE("POST", "/admin/site-collections/{id}", "SITE_COLLECTION"),

    ACL_UPDATE("PUT", "/api/admin/acl/{resourceType}/{resourceKey}", "ACL"),
    ADMIN_PERMISSION_UPDATE("PUT", "/api/admin/users/{id}/menu-permissions", "ADMIN_USER"),
    ADMIN_OTP_ENABLE("POST", "/admin/otp", "ADMIN_USER"),
    ADMIN_OTP_DISABLE("POST", "/admin/otp/disable", "ADMIN_USER"),
    ADMIN_OTP_RESET("DELETE", "/api/admin/users/{id}/otp", "ADMIN_USER"),
    ADMIN_GITHUB_LINK("GET", "/admin/login/github/callback", "ADMIN_USER"),
    ADMIN_GITHUB_UNLINK("GET", "/admin/login/github/callback", "ADMIN_USER"),

    /** The Google account the admin screen reads Analytics with, connected (no address in the detail) and disconnected. */
    GOOGLE_ANALYTICS_CONNECT("GET", "/admin/google-analytics/callback", "GOOGLE_ANALYTICS"),
    GOOGLE_ANALYTICS_DISCONNECT("DELETE", "/api/admin/google-analytics/connection", "GOOGLE_ANALYTICS"),

    MEMBER_CREATE("POST", "/api/admin/members", "MEMBER"),
    MEMBER_INFO_UPDATE("PUT", "/api/admin/members/{id}", "MEMBER"),
    /** An administrator seeing a member's nickname, username, email and IP whole (the lists show them masked). */
    MEMBER_INFO_VIEW("POST", "/api/admin/members/{id}/info", "MEMBER"),
    /** The same by opening the edit dialog, saved or not. */
    MEMBER_INFO_EDIT_VIEW("POST", "/api/admin/members/{id}/info/edit", "MEMBER"),
    WITHDRAWN_MEMBER_INFO_VIEW("POST", "/api/admin/withdrawn-members/{id}/info", "MEMBER"),
    /** An administrator seeing the member and IP of a row of a log screen whole; target the member, detail {@code row=<menu>:<id>}. */
    LOG_MEMBER_VIEW("POST", "/api/admin/{log}/{id}/personal", "MEMBER"),
    /** The same for a row without a member (only its IP); target {@code <menu>:<id>}. */
    LOG_ADDRESS_VIEW("POST", "/api/admin/{log}/{id}/personal", "LOG"),
    MEMBER_PROFILE_EDIT("PUT", "/api/admin/members/{id}/profile", "MEMBER"),
    MEMBER_EMAIL_VERIFIED_SET("PUT", "/api/admin/members/{id}/email-verified", "MEMBER"),
    MEMBER_SOCIAL_ADMIN_UNLINK("DELETE", "/api/admin/members/{id}/social/{provider}", "MEMBER"),
    /** A mail with a link to connect another SNS account, sent to a member by an administrator, and taken back. */
    MEMBER_SOCIAL_MAIL_SEND("POST", "/api/admin/members/{id}/social-mail", "MEMBER"),
    MEMBER_SOCIAL_MAIL_CANCEL("DELETE", "/api/admin/members/{id}/social-mail", "MEMBER"),
    /** A member ended the connection at the SNS itself (no administrator; detail {@code provider=, linkKept=true|false}). */
    MEMBER_SOCIAL_DISCONNECTED("POST", "/webhooks/social/{provider}", "MEMBER"),
    MEMBER_GROUP_UPDATE("PATCH", "/api/admin/members/{id}/groups", "MEMBER"),
    MEMBER_STATUS_UPDATE("PATCH", "/api/admin/members/{id}/status", "MEMBER"),
    /** An administrator let in a member kept out by too many wrong passwords. */
    MEMBER_SIGN_IN_UNLOCK("DELETE", "/api/admin/members/{id}/sign-in-lock", "MEMBER"),
    MEMBER_DELETE("DELETE", "/api/admin/members/{id}", "MEMBER"),
    /** Purged for good; by an administrator the detail keeps {@code member=ad***}, by the server why ({@code auto=true} ...). */
    MEMBER_PURGE("POST", "/api/admin/withdrawn-members/{id}/purge", "MEMBER"),
    MEMBER_RESTORE("POST", "/api/admin/withdrawn-members/{id}/restore", "MEMBER"),
    /** One member's level; detail {@code from=<n>,to=<m>}. */
    MEMBER_LEVEL_UPDATE("PATCH", "/api/admin/members/{id}/level", "MEMBER"),
    /** Members at a level or above moved to another; target {@code from}, detail {@code from=<n>,to=<m>,count=<k>}. */
    MEMBER_LEVEL_BULK_UPDATE("POST", "/api/admin/members/levels", "MEMBER"),
    /** The latest bulk change taken back; detail {@code from=<m>,to=<n>,count=<k>,left=<changed on their own since>}. */
    MEMBER_LEVEL_BULK_UNDO("POST", "/api/admin/members/levels/undo/{id}", "MEMBER"),
    /** The highest member level; detail {@code from=<n>,to=<m>}. */
    LEVEL_HIGHEST_UPDATE("PUT", "/api/admin/member-levels/highest", "MEMBER_LEVEL"),
    /** The latest lowering taken back; detail as the bulk one, and {@code others=<rules, mailings and settings>}. */
    LEVEL_HIGHEST_UNDO("POST", "/api/admin/member-levels/highest/undo/{id}", "MEMBER_LEVEL"),
    /** A level's name or icon; detail {@code changed=name,icon}. */
    LEVEL_UPDATE("PUT", "/api/admin/member-levels/{level}", "MEMBER_LEVEL"),

    /** Actions members take on their own account (sign-up, profile page). */
    MEMBER_REGISTER(AuditLogKind.MEMBER, "POST", "/register", "MEMBER"),
    MEMBER_UPDATE(AuditLogKind.MEMBER, "POST", "/my/profile", "MEMBER"),
    MEMBER_WITHDRAW(AuditLogKind.MEMBER, "POST", "/my/withdraw", "MEMBER"),
    /** The generated username of an SNS sign-up replaced by the member (allowed once). */
    MEMBER_USERNAME_CHANGE(AuditLogKind.MEMBER, "POST", "/my/username", "MEMBER"),
    /** A new password set through the link mailed by the password recovery page. */
    MEMBER_PASSWORD_RESET(AuditLogKind.MEMBER, "POST", "/reset-password", "MEMBER"),
    /** A member verified their email through the mailed link (detail {@code level=<n>} when it raised the level). */
    MEMBER_EMAIL_VERIFY(AuditLogKind.MEMBER, "POST", "/verify-email", "MEMBER"),
    /** A member deleted their own attendance greeting (its points are taken back). */
    ATTENDANCE_DELETE(AuditLogKind.MEMBER, "POST", "/attendance/{id}/delete", "ATTENDANCE"),
    /** An administrator deleted someone's attendance greeting (the points stay). */
    ATTENDANCE_ADMIN_DELETE("POST", "/attendance/{id}/remove", "ATTENDANCE"),
    /** A member deleted their own candidate for the daily vote while it waited. */
    DAILY_VOTE_DELETE(AuditLogKind.MEMBER, "POST", "/games/vote/candidates/{id}/delete", "DAILY_VOTE"),
    /** An administrator took a member's daily vote candidate down. */
    DAILY_VOTE_ADMIN_REMOVE("POST", "/games/vote/candidates/{id}/report", "DAILY_VOTE"),
    /** An administrator closed a member's daily vote candidate as secret; its reports can close it too, which is not logged. */
    DAILY_VOTE_ADMIN_CLOSE("POST", "/games/vote/candidates/{id}/close", "DAILY_VOTE"),
    /** An administrator opened a closed one again. */
    DAILY_VOTE_ADMIN_OPEN("POST", "/games/vote/candidates/{id}/open", "DAILY_VOTE"),
    /** An administrator put a photo on a candidate or on the vote of now ({@code candidate=<id>}, {@code vote=<id>}). */
    DAILY_VOTE_ADMIN_PHOTO("POST", "/games/vote/photos", "DAILY_VOTE"),
    /** An administrator took a photo away or put another in its place. */
    DAILY_VOTE_ADMIN_PHOTO_REMOVE("POST", "/games/vote/photos", "DAILY_VOTE"),
    /** The kept questions of the daily vote: one added, changed (words or photos), deleted, put in another place, or a used one put back. */
    DAILY_VOTE_QUESTION_CREATE("POST", "/api/admin/minigames/vote/questions", "DAILY_VOTE_QUESTION"),
    DAILY_VOTE_QUESTION_UPDATE("POST", "/api/admin/minigames/vote/questions/{id}", "DAILY_VOTE_QUESTION"),
    DAILY_VOTE_QUESTION_DELETE("DELETE", "/api/admin/minigames/vote/questions/{id}", "DAILY_VOTE_QUESTION"),
    DAILY_VOTE_QUESTION_MOVE("POST", "/api/admin/minigames/vote/questions/{id}/move", "DAILY_VOTE_QUESTION"),
    DAILY_VOTE_QUESTION_REUSE("POST", "/api/admin/minigames/vote/questions/{id}/again", "DAILY_VOTE_QUESTION"),
    /**
     * SNS sign-up and links (detail: {@code provider=<id>}). Both finish where the provider sends the browser back, or
     * on the page that asks what was missing (sign-up details, or the existing account's password).
     */
    MEMBER_SOCIAL_REGISTER(AuditLogKind.MEMBER, "GET", "/login/oauth2/code/{provider}", "MEMBER"),
    /** Another SNS account connected through that mail, in place of the ones linked before. */
    MEMBER_SOCIAL_CONNECT(AuditLogKind.MEMBER, "GET", "/login/oauth2/code/{provider}", "MEMBER"),
    MEMBER_SOCIAL_LINK(AuditLogKind.MEMBER, "GET", "/login/oauth2/code/{provider}", "MEMBER"),
    MEMBER_SOCIAL_UNLINK(AuditLogKind.MEMBER, "POST", "/my/social/{provider}/unlink", "MEMBER"),
    /** Optional agreements kept or withdrawn on the member page (detail: {@code <document>=agreed|withdrawn}). */
    MEMBER_CONSENT_UPDATE(AuditLogKind.MEMBER, "POST", "/my/consents", "MEMBER"),
    /** The member saved their profile text or its 프로필 공개 box (never the text). */
    MEMBER_BIO_UPDATE(AuditLogKind.MEMBER, "POST", "/my/bio", "MEMBER"),
    /** The member uploaded a nickname icon, or took it away (detail {@code removed}). */
    MEMBER_ICON_UPDATE(AuditLogKind.MEMBER, "POST", "/my/icon", "MEMBER"),
    /** The member changed their 내 글 모음 (detail: what, e.g. {@code opened}, {@code style=LIST}, {@code post+<id>}). */
    /** A member took their post down from the site collections, or allowed it again; detail {@code post=<id>, down|allowed}. */
    SITE_COLLECTION_TAKEDOWN(AuditLogKind.MEMBER, "POST", "/my/site-collections/takedown", "MEMBER"),
    /** A 사이트 모음 changed by the member who manages it; the detail says which and what, not the text. */
    SITE_COLLECTION_MANAGE(AuditLogKind.MEMBER, "POST", "/my/site-collections/{id}", "MEMBER"),
    MEMBER_COLLECTION_UPDATE(AuditLogKind.MEMBER, "POST", "/my/collection", "MEMBER"),
    /** The member ended every sign-in but the one in use (other browsers, the app, AI apps). */
    MEMBER_SIGN_OUT_OTHERS(AuditLogKind.MEMBER, "POST", "/api/v1/me/sign-ins/end-others", "MEMBER"),
    /** The member ended one other sign-in (detail {@code device=<name>}). */
    MEMBER_SIGN_OUT_DEVICE(AuditLogKind.MEMBER, "POST", "/my/sign-ins/end", "MEMBER"),
    /** The member allowed an AI app to read the site as them (MCP connector; detail {@code app=<name>}). */
    MEMBER_MCP_CONNECT(AuditLogKind.MEMBER, "POST", "/oauth/authorize", "MEMBER"),
    /** The member ended an AI app's access (detail {@code app=<name>}). */
    MEMBER_MCP_DISCONNECT(AuditLogKind.MEMBER, "POST", "/my/ai/apps/{id}/delete", "MEMBER"),
    /** The member kept their posts and comments away from AI apps, or showed them again (detail {@code hidden=true|false}). */
    MEMBER_MCP_HIDDEN_UPDATE(AuditLogKind.MEMBER, "POST", "/my/ai", "MEMBER"),
    // Members' messages: who sent how many (never titles, text or receivers' names); blocks name the other member's id.
    MESSAGE_SEND(AuditLogKind.MEMBER, "POST", "/messages/write", "MESSAGE"),
    MESSAGE_BLOCK(AuditLogKind.MEMBER, "POST", "/my/blocks", "MEMBER"),
    MESSAGE_UNBLOCK(AuditLogKind.MEMBER, "POST", "/my/blocks/{member}/delete", "MEMBER"),
    /** The member gave points to another member (detail {@code points=<n>,fee=<n>}; who received is in the point history). */
    POINT_GIFT(AuditLogKind.MEMBER, "POST", "/my/points/gift", "MEMBER"),

    GROUP_CREATE("POST", "/api/admin/member-groups", "MEMBER_GROUP"),
    GROUP_UPDATE("PUT", "/api/admin/member-groups/{id}", "MEMBER_GROUP"),
    GROUP_PLACE("PATCH", "/api/admin/member-groups/{id}/place", "MEMBER_GROUP"),
    GROUP_DELETE("DELETE", "/api/admin/member-groups/{id}", "MEMBER_GROUP"),

    BOARD_GROUP_CREATE("POST", "/api/admin/board-groups", "BOARD_GROUP"),
    BOARD_GROUP_UPDATE("PUT", "/api/admin/board-groups/{id}", "BOARD_GROUP"),
    BOARD_GROUP_PLACE("PATCH", "/api/admin/board-groups/{id}/place", "BOARD_GROUP"),
    BOARD_GROUP_DELETE("DELETE", "/api/admin/board-groups/{id}", "BOARD_GROUP"),
    BOARD_CREATE("POST", "/api/admin/boards", "BOARD"),
    BOARD_UPDATE("PUT", "/api/admin/boards/{id}", "BOARD"),
    /** A board one place up or down within its group (게시판 그룹 화면 ▲▼). */
    BOARD_PLACE("PATCH", "/api/admin/board-groups/boards/{id}/place", "BOARD"),
    BOARD_DELETE("DELETE", "/api/admin/boards/{id}", "BOARD"),
    /** Detail {@code enabled=<bool>} and the five scores. */
    BOARD_POINT_UPDATE("PUT", "/api/admin/boards/{id}/points", "BOARD"),
    /** Detail {@code skin=<id>} and the skin's settings ({@code name=value}). */
    BOARD_SKIN_OPTIONS_UPDATE("PUT", "/api/admin/boards/{id}/skin-options", "BOARD"),
    /** Detail {@code template=on|off, templateLength=<n>, notice=<position>, noticeLength=<n>} (never the texts). */
    BOARD_WRITE_TEXTS_UPDATE("PUT", "/api/admin/boards/{id}/write-texts", "BOARD"),
    /** An administrator marking or unmarking a notice (detail {@code board=<code>, notice=true|false}). */
    BOARD_NOTICE_UPDATE("PUT", "/api/admin/boards/{id}/articles/{articleId}/notice", "ARTICLE"),
    /** An administrator making a post secret or not (detail {@code board=<code>, secret=true|false}). */
    BOARD_SECRET_UPDATE("PUT", "/api/admin/boards/{id}/articles/{articleId}/secret", "ARTICLE"),
    /**
     * An administrator setting a report's status, for every report of its post or comment (target: the report; detail
     * {@code board=<code or id>, target=ARTICLE|COMMENT:<id>, status=<status>, reports=<n>}).
     */
    REPORT_STATUS_UPDATE("PUT", "/api/admin/reports/{id}/status", "REPORT"),
    REPORT_FALSE_MARK("PUT", "/api/admin/reports/{id}/false", "REPORT"),

    /** An administrator gives a member points (negative: takes them); detail {@code points=<n>}, never the reason. */
    POINT_GRANT("POST", "/api/admin/points/grants", "MEMBER"),

    IP_BLOCK_CREATE("POST", "/api/admin/ip-blocks", "ACCESS_BLOCK"),
    IP_BLOCK_UPDATE("PUT", "/api/admin/ip-blocks/{id}", "ACCESS_BLOCK"),
    IP_BLOCK_DELETE("DELETE", "/api/admin/ip-blocks/{id}", "ACCESS_BLOCK"),

    EMAIL_DOMAIN_BLOCK_CREATE("POST", "/api/admin/email-domain-blocks", "ACCESS_BLOCK"),
    EMAIL_DOMAIN_BLOCK_UPDATE("PUT", "/api/admin/email-domain-blocks/{id}", "ACCESS_BLOCK"),
    EMAIL_DOMAIN_BLOCK_DELETE("DELETE", "/api/admin/email-domain-blocks/{id}", "ACCESS_BLOCK"),

    /** An administrator removing a post from the popular posts: blocked, never registered again (detail {@code board=<board id>}). */
    POPULAR_ARTICLE_BLOCK("PUT", "/api/admin/popular-articles/{id}/block", "ARTICLE"),
    /** An administrator putting a blocked popular post back (detail {@code board=<board id>}). */
    POPULAR_ARTICLE_UNBLOCK("DELETE", "/api/admin/popular-articles/{id}/block", "ARTICLE"),

    /** Which boards AI apps may read (MCP connector; detail {@code open=<n>, closed=<n>}). */
    MCP_BOARDS_UPDATE("PUT", "/api/admin/mcp/boards", "BOARD"),
    /** An administrator ended a member's AI app connection (target: the member; detail {@code app=<name>}). */
    MCP_CONNECTION_DELETE("DELETE", "/api/admin/mcp/connections/{id}", "MEMBER"),

    /** An administrator sent a test mail from 메일 설정 (no address or content recorded). */
    MAIL_TEST("POST", "/api/admin/mail/test", "SITE_SETTING"),

    /** A past month's partition dropped with its rows (target: the partition name; detail {@code rows=, bytes=}). */
    PARTITION_DROP("DELETE", "/api/admin/partitions/{table}/{month}", "PARTITION"),

    /** An administrator confirmed an admin alert (target: its id; detail {@code kind=}). */
    /** The same for an alert about blocking, on 차단 알림. */
    BLOCK_ALERT_CONFIRM("POST", "/api/admin/block-alerts/{id}/confirm", "ADMIN_ALERT"),
    ADMIN_ALERT_CONFIRM("POST", "/api/admin/system-alerts/{id}/confirm", "ADMIN_ALERT"),

    /** 긴급 알림 recipients (target: the recipient id; detail {@code kinds=}, never the address). */
    EMERGENCY_RECIPIENT_CREATE("POST", "/api/admin/emergency-alerts/recipients", "EMERGENCY_RECIPIENT"),
    EMERGENCY_RECIPIENT_UPDATE("PUT", "/api/admin/emergency-alerts/recipients/{id}", "EMERGENCY_RECIPIENT"),
    EMERGENCY_RECIPIENT_DELETE("DELETE", "/api/admin/emergency-alerts/recipients/{id}", "EMERGENCY_RECIPIENT"),
    /** A test mail sent to one recipient (target: the recipient id; detail {@code sent=true|false}). */
    EMERGENCY_TEST("POST", "/api/admin/emergency-alerts/recipients/{id}/test", "EMERGENCY_RECIPIENT"),

    BANNER_GROUP_CREATE("POST", "/api/admin/banner-groups", "BANNER_GROUP"),
    BANNER_GROUP_UPDATE("PUT", "/api/admin/banner-groups/{id}", "BANNER_GROUP"),
    BANNER_GROUP_DELETE("DELETE", "/api/admin/banner-groups/{id}", "BANNER_GROUP"),
    /** Detail {@code type=IMAGE|ADSENSE}, or {@code active=true|false} when only switched on or off. */
    BANNER_CREATE("POST", "/api/admin/banners", "BANNER"),
    BANNER_UPDATE("PUT", "/api/admin/banners/{id}", "BANNER"),
    BANNER_DELETE("DELETE", "/api/admin/banners/{id}", "BANNER"),

    /** Popup notices; detail {@code type=LAYER|TOP_BAR}, or {@code active=true|false} when only switched on or off. */
    POPUP_CREATE("POST", "/api/admin/popups", "POPUP"),
    POPUP_UPDATE("PUT", "/api/admin/popups/{id}", "POPUP"),
    POPUP_PLACE("PATCH", "/api/admin/popups/{id}/place", "POPUP"),
    POPUP_DELETE("DELETE", "/api/admin/popups/{id}", "POPUP"),

    /** Logos shown for a period; detail {@code active=true|false} when only switched on or off. */
    /** To whom a board offers "AI 답 보기" (target: the board; detail {@code audience=OFF|ADMINS|MEMBERS}). */
    AI_ANSWER_BOARD_UPDATE("PUT", "/api/admin/ai-answers/boards", "BOARD"),
    /** Every post vector thrown away, to be made again; no target. */
    AI_ANSWER_REBUILD("POST", "/api/admin/ai-answers/rebuild", null),

    /** What an AI told of a link taken off every post that has it (target: the post it was done in; detail {@code site=host}). */
    LINK_SUMMARY_REMOVE("POST", "/boards/{code}/{id}/link-summary/remove-everywhere", "ARTICLE"),

    SITE_LOGO_CREATE("POST", "/api/admin/site-logos", "SITE_LOGO"),
    SITE_LOGO_UPDATE("PUT", "/api/admin/site-logos/{id}", "SITE_LOGO"),
    SITE_LOGO_DELETE("DELETE", "/api/admin/site-logos/{id}", "SITE_LOGO"),

    /** Marketing mailings; detail {@code channel=..., audience=...}. */
    MARKETING_CREATE("POST", "/api/admin/marketing", "MARKETING"),
    MARKETING_CANCEL("POST", "/api/admin/marketing/{id}/cancel", "MARKETING"),
    MARKETING_DELETE("DELETE", "/api/admin/marketing/{id}", "MARKETING"),
    MARKETING_STOP("POST", "/api/admin/marketing/{id}/stop", "MARKETING"),
    MARKETING_RECALL("POST", "/api/admin/marketing/{id}/recall", "MARKETING"),

    /** Posts by members (actor: the member; target: the post; detail: {@code board=<code>}). */
    ARTICLE_CREATE(AuditLogKind.BOARD, "POST", "/boards/{code}/write", "ARTICLE"),
    ARTICLE_REPLY(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/reply", "ARTICLE"),
    ARTICLE_UPDATE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/edit", "ARTICLE"),
    /** Also by a board manager deleting someone else's post (detail {@code moderated=true}). */
    ARTICLE_DELETE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/delete", "ARTICLE"),
    /** A Q&A question's author choosing an answer (target the comment, detail {@code article=}, {@code reward=}, {@code paid=}). */
    QNA_ANSWER_CHOOSE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/answer", "COMMENT"),
    /** A 중고장터 post's trade status changed (detail {@code board=<code>, from=<status>, status=<status>, refund=<points>}). */
    MARKET_STATUS_CHANGE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/market-status", "ARTICLE"),
    /** A 구인 post closed by its author or a board manager (detail {@code board=<code>, deadline=<date>}). */
    JOB_CLOSE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/close", "ARTICLE"),
    /** A board manager marking or unmarking a notice (detail {@code notice=true|false}). */
    ARTICLE_NOTICE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/notice", "ARTICLE"),
    /** An administrator marking or unmarking a site-wide notice (detail {@code board=<code>, global_notice=true|false}). */
    ARTICLE_GLOBAL_NOTICE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/global-notice", "ARTICLE"),
    /**
     * A board manager copying or moving a post (on the target board; target: the new post; detail
     * {@code board=<target>, from=<source code>/<source id>}).
     */
    ARTICLE_COPY(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/copy", "ARTICLE"),
    ARTICLE_MOVE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/copy", "ARTICLE"),
    /** A board manager or administrator making someone's post secret or not (detail {@code secret=true|false}). */
    ARTICLE_SECRET(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/secret", "ARTICLE"),
    /** Closing a post's comments or opening them (detail {@code closed=true|false}, {@code moderated=true} when not its author). */
    ARTICLE_COMMENTS_CLOSE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments-closed", "ARTICLE"),
    /**
     * A board manager marking that what the author of an answered question wrote after that needs no answer, or taking it
     * back (detail {@code board=<code>, comment=<id>, settled=true|false}).
     */
    ARTICLE_SETTLE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/settled", "ARTICLE"),
    /** A board manager seeing the name and contact of an inquiry whole (never themselves in the detail). */
    ARTICLE_PERSONAL_VIEW(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/personal", "ARTICLE"),
    /**
     * A board manager setting a report's status on their board, for every report of its post or comment (target: the
     * report; detail {@code board=<code>, target=ARTICLE|COMMENT:<id>, status=<status>, reports=<n>}).
     */
    REPORT_HANDLE(AuditLogKind.BOARD, "POST", "/boards/{code}/reports/{id}/status", "REPORT"),

    /**
     * The site changed addresses in what a member wrote: advertising marks taken out, a short affiliate link replaced
     * by the product's (detail {@code board=<code>, links=<count>} and each {@code <as written> → <as stored>}, left
     * out where not everyone may read the post or comment).
     */
    ARTICLE_LINK_CHANGE(AuditLogKind.BOARD, "POST", "/boards/{code}/write", "ARTICLE"),
    COMMENT_LINK_CHANGE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments", "COMMENT"),

    /** Comments by members (target: the comment; detail: {@code board=<code>, article=<id>}, {@code parent=<id>} for a reply). */
    COMMENT_CREATE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments", "COMMENT"),
    COMMENT_UPDATE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments/{commentId}/edit", "COMMENT"),
    /** Also by a board manager ({@code moderated=true}); {@code kept=replies} when the row stays for its replies. */
    COMMENT_DELETE(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments/{commentId}/delete", "COMMENT"),
    /** A board manager or administrator making someone's comment secret or not (detail {@code secret=true|false}). */
    COMMENT_SECRET(AuditLogKind.BOARD, "POST", "/boards/{code}/{id}/comments/{commentId}/secret", "COMMENT");

    private final AuditLogKind kind;
    private final String httpMethod;
    private final String path;
    private final String targetType;

    /** An administrator's action, written to {@code admin_audit_logs}. */
    AuditAction(String httpMethod, String path, String targetType) {
        this(AuditLogKind.ADMIN, httpMethod, path, targetType);
    }

    AuditAction(AuditLogKind kind, String httpMethod, String path, String targetType) {
        this.kind = kind;
        this.httpMethod = httpMethod;
        this.path = path;
        this.targetType = targetType;
    }

    /** The audit table the action is written to. */
    public AuditLogKind kind() {
        return kind;
    }

    /** HTTP method of the audited endpoint, or {@code null} for security events. */
    public String httpMethod() {
        return httpMethod;
    }

    /** Path pattern of the audited endpoint, or {@code null} for security events. */
    public String path() {
        return path;
    }

    /** Kind of record the action changes ({@code target_type} of the admin and board logs), or {@code null}. */
    public String targetType() {
        return targetType;
    }
}
