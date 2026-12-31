package com.javaboard.service.system;

import java.util.Set;

/**
 * What raises admin alerts about somebody stopped or somebody to stop (throttling, sign-in failures) names their kinds
 * here, and they are listed on 차단 알림 ({@link AdminAlertPlace#BLOCKS}). Every other alert is listed on 시스템 알림 ({@link AdminAlertPlace#SYSTEM}).
 */
public interface BlockAlertSource {

    Set<String> blockAlertKinds();
}
