package com.javaboard.service.member;

import java.util.regex.Pattern;

/**
 * How the member lists of the admin screens show a member before an administrator asks to see them ("개인정보 보기",
 * {@link MemberInfoViewService}): the nickname keeps its first letter, the username its first two, the email the
 * first two letters before {@code @} and its domain, the IP address its first three parts, a time nothing. The rest
 * becomes {@code *}, at least two, so a short value does not show its length. {@code null} stays {@code null}.
 */
public final class MemberMask {

    private static final String HIDDEN = "*";
    private static final Pattern PHONE = Pattern.compile("(0\\d{1,2}-?)\\d{3,4}(-?\\d{4})");

    private MemberMask() {
    }

    /** {@code 서버장인} → {@code 서***}. */
    public static String nickname(String nickname) {
        return keep(nickname, 1);
    }

    /** {@code server_lee} → {@code se********}. */
    public static String username(String username) {
        return keep(username, 2);
    }

    /**
     * A username left in the record of a purge ({@link MemberPurgeService}): {@code server_lee} → {@code se***}. Less than
     * {@link #username}, as it stays after the member is gone: never how long it was, and one letter of the shortest (four).
     */
    public static String purgedUsername(String username) {
        return prefix(username, username.length() > 4 ? 2 : 1) + HIDDEN.repeat(3);
    }

    /** {@code lee.server@naver.com} → {@code le****@naver.com}. */
    public static String email(String email) {
        if (email == null) {
            return null;
        }
        int at = email.lastIndexOf('@');
        if (at < 0) {
            return keep(email, 2);
        }
        return prefix(email.substring(0, at), 2) + HIDDEN.repeat(4) + email.substring(at);
    }

    /**
     * A phone number or an email address someone left: {@code 010-2345-5678} → {@code 010-****-5678}, an email as
     * {@link #email}.
     */
    public static String contact(String contact) {
        if (contact == null) {
            return null;
        }
        var phone = PHONE.matcher(contact);
        return phone.matches() ? phone.group(1) + HIDDEN.repeat(4) + phone.group(2) : email(contact);
    }

    /** {@code 121.140.33.208} → {@code 121.140.33.*}; an IPv6 address keeps its first three groups. */
    public static String ip(String ip) {
        if (ip == null) {
            return null;
        }
        char separator = ip.indexOf(':') >= 0 ? ':' : '.';
        int end = -1;
        for (int i = 0; i < 3; i++) {
            end = ip.indexOf(separator, end + 1);
            if (end < 0) {
                return HIDDEN;
            }
        }
        return ip.substring(0, end + 1) + HIDDEN;
    }

    /** {@code 2027-01-02 07:12:33} → {@code ****-**-** **:**:**}. */
    public static String time(String formatted) {
        return formatted == null ? null : formatted.replaceAll("\\d", HIDDEN);
    }

    private static String keep(String value, int shown) {
        if (value == null) {
            return null;
        }
        var start = prefix(value, shown);
        int rest = value.codePointCount(0, value.length()) - start.codePointCount(0, start.length());
        return start + HIDDEN.repeat(Math.max(2, rest));
    }

    /** The first {@code shown} letters (whole code points), fewer when the value is that short. */
    private static String prefix(String value, int shown) {
        int letters = Math.min(shown, value.codePointCount(0, value.length()) - 1);
        return letters <= 0 ? "" : value.substring(0, value.offsetByCodePoints(0, letters));
    }
}
