package com.javaboard.service.report;

import com.javaboard.domain.report.ReportTarget;

import java.util.Collection;
import java.util.Map;

/**
 * Something outside the boards that members report and an administrator takes down right on the reports screen. A bean of
 * this kind gives its rows there their place and link, and does the taking down when 내리기 is pressed. Its reports are
 * made and counted through {@link KindReports}.
 */
public interface ReportedKind {

    ReportTarget target();

    /** Where those of {@code ids} that are still there stand; what is gone is left out. */
    Map<Long, Place> places(Collection<Long> ids);

    /** Takes it down for the administrator {@code adminUserId}, in the transaction that finishes its reports. */
    void takeDown(Long adminUserId, Long id);

    /**
     * @param label   what it is now, beside its kind
     * @param link    the page it is on
     * @param standing whether it can still be taken down
     */
    record Place(String label, String link, boolean standing) {
    }
}
