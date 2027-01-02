package com.javaboard.controller.admin.audit;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.audit.AuditActions;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Badge colors (Tailwind classes) for audit actions, used by {@code templates/admin/badges.html} as
 * {@code @auditActionBadges}. Classes here are picked up by the Tailwind build (tailwind.config.js scans Java sources).
 */
@Component("auditActionBadges")
public class AuditActionBadges {

    static final String OTHER = "bg-slate-100 text-slate-700 ring-slate-200";
    private static final Map<AuditAction, String> CLASSES = new EnumMap<>(AuditAction.class);

    static {
        CLASSES.put(AuditAction.LOGIN_SUCCESS, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.ADMIN_LOGIN_SUCCESS, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.SOCIAL_LOGIN_SUCCESS, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.LOGIN_FAILURE, "bg-amber-50 text-amber-800 ring-amber-200");
        CLASSES.put(AuditAction.ACCESS_DENIED, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.TURNSTILE_FAILURE, "bg-amber-50 text-amber-800 ring-amber-200");
        CLASSES.put(AuditAction.MARKETING_LINK_REFUSED, "bg-amber-50 text-amber-800 ring-amber-200");
        CLASSES.put(AuditAction.TURNSTILE_UNAVAILABLE, "bg-slate-100 text-slate-700 ring-slate-300");
        CLASSES.put(AuditAction.SITE_SETTING_UPDATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_SETTING_FILE_DOWNLOAD, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.SITE_SETTING_ARRANGE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.SITE_SETTING_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.SITE_SETTING_GROUP_CREATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.SITE_SETTING_GROUP_UPDATE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.SITE_SETTING_GROUP_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ADMIN_MENU_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.ADMIN_MENU_HIDE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.ADMIN_MENU_RESET, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ADMIN_MENU_ARRANGE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.ADMIN_MENU_GROUP_CREATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.ADMIN_MENU_GROUP_UPDATE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.ADMIN_MENU_GROUP_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ACL_UPDATE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.ADMIN_PERMISSION_UPDATE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.ADMIN_OTP_ENABLE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.ADMIN_OTP_DISABLE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.ADMIN_OTP_RESET, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.ADMIN_GITHUB_LINK, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.ADMIN_GITHUB_UNLINK, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.GOOGLE_ANALYTICS_CONNECT, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.GOOGLE_ANALYTICS_DISCONNECT, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.ADMIN_USER_CREATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.ADMIN_USER_UPDATE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.ADMIN_USER_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ADMIN_USER_APPOINT, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.ADMIN_USER_DISMISS, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ADMIN_USER_STANDING, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.MEMBER_CREATE, "bg-teal-50 text-teal-700 ring-teal-200");
        CLASSES.put(AuditAction.MEMBER_INFO_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_PROFILE_EDIT, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.MEMBER_EMAIL_VERIFIED_SET, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_ADMIN_UNLINK, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_MAIL_SEND, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_MAIL_CANCEL, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_DISCONNECTED, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_GROUP_UPDATE, "bg-cyan-50 text-cyan-700 ring-cyan-200");
        CLASSES.put(AuditAction.MEMBER_STATUS_UPDATE, "bg-fuchsia-50 text-fuchsia-700 ring-fuchsia-200");
        CLASSES.put(AuditAction.MEMBER_SIGN_IN_UNLOCK, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.MEMBER_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MEMBER_INFO_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.MEMBER_INFO_EDIT_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.WITHDRAWN_MEMBER_INFO_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.LOG_MEMBER_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.LOG_ADDRESS_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.MEMBER_LEVEL_UPDATE, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.MEMBER_LEVEL_BULK_UPDATE, "bg-yellow-100 text-yellow-900 ring-yellow-400");
        CLASSES.put(AuditAction.MEMBER_LEVEL_BULK_UNDO, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.LEVEL_HIGHEST_UNDO, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.LEVEL_HIGHEST_UPDATE, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.LEVEL_UPDATE, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.MEMBER_PURGE, "bg-red-100 text-red-800 ring-red-300");
        CLASSES.put(AuditAction.MEMBER_RESTORE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.MEMBER_REGISTER, "bg-emerald-50 text-emerald-800 ring-emerald-300");
        CLASSES.put(AuditAction.MEMBER_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_WITHDRAW, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_USERNAME_CHANGE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_PASSWORD_RESET, "bg-amber-50 text-amber-800 ring-amber-200");
        CLASSES.put(AuditAction.MEMBER_EMAIL_VERIFY, "bg-emerald-50 text-emerald-800 ring-emerald-300");
        CLASSES.put(AuditAction.ATTENDANCE_DELETE, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.ATTENDANCE_ADMIN_DELETE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.DAILY_VOTE_DELETE, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.DAILY_VOTE_ADMIN_REMOVE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.DAILY_VOTE_ADMIN_CLOSE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.DAILY_VOTE_ADMIN_OPEN, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.DAILY_VOTE_ADMIN_PHOTO, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.DAILY_VOTE_ADMIN_PHOTO_REMOVE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.DAILY_VOTE_QUESTION_CREATE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.DAILY_VOTE_QUESTION_DELETE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.DAILY_VOTE_QUESTION_UPDATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.DAILY_VOTE_QUESTION_MOVE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.DAILY_VOTE_QUESTION_REUSE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_REGISTER, "bg-emerald-50 text-emerald-800 ring-emerald-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_CONNECT, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_LINK, "bg-yellow-50 text-yellow-800 ring-yellow-300");
        CLASSES.put(AuditAction.MEMBER_SOCIAL_UNLINK, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_CONSENT_UPDATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.MEMBER_BIO_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_ICON_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.SITE_COLLECTION_ASSIGN, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.SITE_COLLECTION_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.SITE_COLLECTION_MANAGE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.SITE_COLLECTION_TAKEDOWN, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_COLLECTION_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MEMBER_SIGN_OUT_OTHERS, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_SIGN_OUT_DEVICE, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_MCP_CONNECT, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.MEMBER_MCP_DISCONNECT, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MEMBER_MCP_HIDDEN_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.MCP_BOARDS_UPDATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.MCP_CONNECTION_DELETE, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.MESSAGE_SEND, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.MESSAGE_BLOCK, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.MESSAGE_UNBLOCK, "bg-stone-100 text-stone-700 ring-stone-300");
        CLASSES.put(AuditAction.GROUP_CREATE, "bg-lime-50 text-lime-800 ring-lime-200");
        CLASSES.put(AuditAction.GROUP_UPDATE, "bg-lime-50 text-lime-800 ring-lime-200");
        CLASSES.put(AuditAction.GROUP_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.GROUP_DELETE, "bg-lime-50 text-lime-800 ring-lime-200");
        CLASSES.put(AuditAction.BOARD_GROUP_CREATE, "bg-purple-50 text-purple-700 ring-purple-200");
        CLASSES.put(AuditAction.BOARD_GROUP_UPDATE, "bg-purple-50 text-purple-700 ring-purple-200");
        CLASSES.put(AuditAction.BOARD_GROUP_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.BOARD_GROUP_DELETE, "bg-purple-50 text-purple-700 ring-purple-200");
        CLASSES.put(AuditAction.BOARD_CREATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.BOARD_UPDATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.BOARD_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.POLICY_DRAFT_SAVE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.POLICY_PUBLISH, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.POLICY_TYPO_FIX, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.POLICY_SCHEDULE_CANCEL, "bg-amber-50 text-amber-800 ring-amber-200");
        CLASSES.put(AuditAction.POLICY_VERSION_DELETE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.BOARD_POINT_UPDATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.BOARD_SKIN_OPTIONS_UPDATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.BOARD_WRITE_TEXTS_UPDATE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.BOARD_NOTICE_UPDATE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.BOARD_SECRET_UPDATE, "bg-slate-100 text-slate-700 ring-slate-300");
        CLASSES.put(AuditAction.REPORT_STATUS_UPDATE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.REPORT_FALSE_MARK, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.POINT_GRANT, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.POINT_GIFT, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.BOARD_DELETE, "bg-pink-50 text-pink-700 ring-pink-200");
        CLASSES.put(AuditAction.IP_BLOCK_CREATE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.IP_BLOCK_UPDATE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.IP_BLOCK_DELETE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.EMAIL_DOMAIN_BLOCK_CREATE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.EMAIL_DOMAIN_BLOCK_UPDATE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.EMAIL_DOMAIN_BLOCK_DELETE, "bg-red-50 text-red-700 ring-red-200");
        CLASSES.put(AuditAction.POPULAR_ARTICLE_BLOCK, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.POPULAR_ARTICLE_UNBLOCK, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.MAIL_TEST, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.PARTITION_DROP, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.ADMIN_ALERT_CONFIRM, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.BLOCK_ALERT_CONFIRM, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.EMERGENCY_RECIPIENT_CREATE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.EMERGENCY_RECIPIENT_UPDATE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.EMERGENCY_RECIPIENT_DELETE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.EMERGENCY_TEST, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.BANNER_GROUP_CREATE, "bg-fuchsia-50 text-fuchsia-700 ring-fuchsia-200");
        CLASSES.put(AuditAction.BANNER_GROUP_UPDATE, "bg-fuchsia-50 text-fuchsia-700 ring-fuchsia-200");
        CLASSES.put(AuditAction.BANNER_GROUP_DELETE, "bg-fuchsia-50 text-fuchsia-700 ring-fuchsia-200");
        CLASSES.put(AuditAction.BANNER_CREATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.BANNER_UPDATE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.BANNER_DELETE, "bg-sky-50 text-sky-700 ring-sky-200");
        CLASSES.put(AuditAction.LINK_SUMMARY_REMOVE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.AI_ANSWER_BOARD_UPDATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.AI_ANSWER_REBUILD, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_LOGO_CREATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_LOGO_UPDATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_LOGO_DELETE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_DECORATION_CREATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_DECORATION_UPDATE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.SITE_DECORATION_DELETE, "bg-indigo-50 text-indigo-700 ring-indigo-200");
        CLASSES.put(AuditAction.POPUP_CREATE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.POPUP_UPDATE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.POPUP_PLACE, "bg-slate-50 text-slate-700 ring-slate-200");
        CLASSES.put(AuditAction.POPUP_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MARKETING_CREATE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MARKETING_CANCEL, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MARKETING_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MARKETING_STOP, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.MARKETING_RECALL, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.ARTICLE_CREATE, "bg-green-50 text-green-700 ring-green-200");
        CLASSES.put(AuditAction.ARTICLE_REPLY, "bg-green-50 text-green-700 ring-green-200");
        CLASSES.put(AuditAction.ARTICLE_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.ARTICLE_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
        CLASSES.put(AuditAction.QNA_ANSWER_CHOOSE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.MARKET_STATUS_CHANGE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.JOB_CLOSE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.ARTICLE_NOTICE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.ARTICLE_GLOBAL_NOTICE, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.ARTICLE_COPY, "bg-teal-50 text-teal-700 ring-teal-200");
        CLASSES.put(AuditAction.ARTICLE_MOVE, "bg-violet-50 text-violet-700 ring-violet-200");
        CLASSES.put(AuditAction.ARTICLE_SECRET, "bg-slate-100 text-slate-700 ring-slate-300");
        CLASSES.put(AuditAction.ARTICLE_COMMENTS_CLOSE, "bg-slate-100 text-slate-700 ring-slate-300");
        CLASSES.put(AuditAction.ARTICLE_SETTLE, "bg-emerald-50 text-emerald-700 ring-emerald-200");
        CLASSES.put(AuditAction.ARTICLE_PERSONAL_VIEW, "bg-amber-50 text-amber-700 ring-amber-200");
        CLASSES.put(AuditAction.ARTICLE_LINK_CHANGE, "bg-teal-50 text-teal-700 ring-teal-200");
        CLASSES.put(AuditAction.COMMENT_LINK_CHANGE, "bg-teal-50 text-teal-700 ring-teal-200");
        CLASSES.put(AuditAction.REPORT_HANDLE, "bg-rose-50 text-rose-700 ring-rose-200");
        CLASSES.put(AuditAction.COMMENT_SECRET, "bg-slate-100 text-slate-700 ring-slate-300");
        CLASSES.put(AuditAction.COMMENT_CREATE, "bg-green-50 text-green-700 ring-green-200");
        CLASSES.put(AuditAction.COMMENT_UPDATE, "bg-blue-50 text-blue-700 ring-blue-200");
        CLASSES.put(AuditAction.COMMENT_DELETE, "bg-orange-50 text-orange-700 ring-orange-200");
    }

    private final AuditActions actions;

    public AuditActionBadges(AuditActions actions) {
        this.actions = actions;
    }

    /**
     * Classes for a stored action name: the core's from this table, a site's from its own {@code badgeClasses};
     * names that are no longer (or not yet) known, or without classes, get a neutral color.
     */
    public String classesFor(String action) {
        return actions.find(action).map(known -> known instanceof AuditAction core
                ? CLASSES.getOrDefault(core, OTHER) : Optional.ofNullable(known.badgeClasses()).orElse(OTHER)).orElse(OTHER);
    }
}
