package com.javaboard.dto.audit;

/** One line under an audit row's "더보기": what the list leaves out (User-Agent, details), read when it is opened. */
public record AuditLogDetail(String label, String value) {
}
