package com.javaboard.service.system;

import com.javaboard.domain.audit.AuditAction;

/**
 * The admin menus that list admin alerts to confirm: those about blocking apart from the system's, which are few and
 * would be lost among them (user decision 2026-12-31). {@link BlockAlertSource} says which kinds are about blocking.
 */
public enum AdminAlertPlace {

    BLOCKS(AdminAlertPlace.BLOCK_MENU, "차단 알림", AuditAction.BLOCK_ALERT_CONFIRM,
            "한도를 넘은 IP를 막은 일, 로그인 실패 급증, 봇 확인을 할 수 없음, 관리자의 개인정보 보기 한도 넘음을 알립니다."),
    SYSTEM(AdminAlertPlace.SYSTEM_MENU, "시스템 알림", AuditAction.ADMIN_ALERT_CONFIRM,
            "예약 작업 실패, 서버 오류, 메일, 디스크, DB처럼 서버에 생긴 일을 알립니다.");

    public static final String BLOCK_MENU = "block-alerts";
    public static final String SYSTEM_MENU = "system-alerts";

    private final String menu;
    private final String label;
    private final AuditAction confirmed;
    private final String about;

    AdminAlertPlace(String menu, String label, AuditAction confirmed, String about) {
        this.menu = menu;
        this.label = label;
        this.confirmed = confirmed;
        this.about = about;
    }

    public String label() {
        return label;
    }

    /** The admin menu whose readers see these alerts and whose managers confirm them. */
    public String menu() {
        return menu;
    }

    /** Which alerts these are, for the screen's help. */
    public String about() {
        return about;
    }

    AuditAction confirmed() {
        return confirmed;
    }
}
