package com.javaboard.service.point.gift;

import com.javaboard.service.member.MemberMask;

import java.util.regex.Pattern;

/** What a gift's two point entries say, each naming the other member; administrators read it with the name masked. */
public final class GiftDescription {

    private static final String SENT = "포인트 선물 → ";
    private static final String RECEIVED = "포인트 선물 ← ";
    private static final Pattern NAMED = Pattern.compile("(" + SENT + "|" + RECEIVED + ")(.*?)( \\(수수료 [\\d,]+점\\))?");

    private GiftDescription() {
    }

    static String sent(String receiver, long fee) {
        return SENT + receiver + (fee > 0 ? String.format(" (수수료 %,d점)", fee) : "");
    }

    static String received(String giver) {
        return RECEIVED + giver;
    }

    /** {@code description} with the other member's nickname masked; any other text stays as it is. */
    public static String masked(String description) {
        var gift = NAMED.matcher(description == null ? "" : description);
        return !gift.matches() ? description
                : gift.group(1) + MemberMask.nickname(gift.group(2)) + (gift.group(3) == null ? "" : gift.group(3));
    }
}
