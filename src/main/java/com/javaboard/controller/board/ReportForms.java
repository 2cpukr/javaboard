package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.report.ReportLimits;
import org.springframework.http.HttpStatus;

/** What the report pages (posts, comments, messages) show on the form instead of an error page. */
public final class ReportForms {

    private ReportForms() {
    }

    /**
     * Already reported (409), a refused reason or text (400 on a field), or the report rules refusing now (403
     * {@link ReportLimits#REFUSED}).
     */
    public static boolean onForm(BusinessException e) {
        return e.getStatus() == HttpStatus.CONFLICT
                || e.getStatus() == HttpStatus.BAD_REQUEST && e.getField() != null
                || e.getStatus() == HttpStatus.FORBIDDEN && ReportLimits.REFUSED.equals(e.getMessage());
    }
}
