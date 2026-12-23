package com.javaboard.service.settings;

import java.util.List;

/**
 * One limit in force now, as administrators read it above the throttling records ({@link AppliedLimits}).
 *
 * @param order      where it is listed (smaller first); limits of one place come together
 * @param place      where it applies ("사이트 화면", "로그인")
 * @param counted    what is counted
 * @param per        whose count it is ("IP마다")
 * @param conditions how many in how long, one text each ("1분 120번"); empty for no limit
 * @param outcome    what happens beyond it
 * @param settingKey a site setting that changes it, or {@code null} when it is written in the code or in the server's {@code .env}
 * @param server     whether it is changed in the server's {@code .env} only
 * @param recorded   whether going over is kept in the throttling records
 */
public record AppliedLimit(int order, String place, String counted, String per, List<String> conditions, String outcome,
                           String settingKey, boolean server, boolean recorded) {

    public static final String PER_MEMBER = "회원마다";
    public static final String PER_ADMIN = "관리자마다";
    public static final String PER_ADDRESS = "IP마다";
    public static final String PER_MEMBER_OR_ADDRESS = "회원마다, 비회원은 IP마다";
    public static final String WHOLE_SITE = "사이트 전체";
    public static final String UNTIL_THE_PERIOD_ENDS = "그 기간이 지날 때까지 거절";
    public static final String UNTIL_TOMORROW = "다음 날까지 거절";

    /** A limit whose excess is kept in the throttling records. */
    public static AppliedLimit throttle(int order, String place, String counted, String per, List<String> conditions,
                                        String outcome, String settingKey) {
        return new AppliedLimit(order, place, counted, per, List.copyOf(conditions), outcome, settingKey, false, true);
    }

    /** One feature's own limit, set by {@code settingKey}: going over refuses that feature only and is not recorded. */
    public static AppliedLimit feature(int order, String place, String counted, String per, List<String> conditions,
                                       String outcome, String settingKey) {
        return new AppliedLimit(order, place, counted, per, List.copyOf(conditions), outcome, settingKey, false, false);
    }

    /** One feature's own limit written in the code. */
    public static AppliedLimit fixed(int order, String place, String counted, String per, List<String> conditions,
                                     String outcome) {
        return feature(order, place, counted, per, conditions, outcome, null);
    }

    /** One feature's own limit set in the server's {@code .env}, which no administrator can change on a screen. */
    public static AppliedLimit server(int order, String place, String counted, String per, List<String> conditions,
                                      String outcome) {
        return new AppliedLimit(order, place, counted, per, List.copyOf(conditions), outcome, null, true, false);
    }

    /** "1분 120번"; nothing when {@code most} is 0 (no limit). */
    public static List<String> most(String period, int most, String unit) {
        return most == 0 ? List.of() : List.of(period + " " + String.format("%,d", most) + unit);
    }
}
