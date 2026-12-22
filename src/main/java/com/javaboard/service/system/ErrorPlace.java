package com.javaboard.service.system;

import org.thymeleaf.exceptions.TemplateProcessingException;

import java.sql.SQLException;
import java.util.Arrays;

/**
 * Names an error for administrators without its message, which may carry personal data or SQL: its type, where in this
 * site's code it came from, and what caused it. Errors with the same name are taken for the same error.
 */
public final class ErrorPlace {

    private static final String SITE = "com.javaboard.";
    /** Every query goes through these, so they do not tell one error from another. */
    private static final String AROUND_QUERIES = "com.javaboard.config.";

    private ErrorPlace() {
    }

    /**
     * E.g. {@code org.springframework.jdbc.BadSqlGrammarException at com.javaboard.service.board.BoardService.find:41
     * (PSQLException 42P01)}: the first place in the site's code, else where it was thrown; the template of a page that
     * could not be drawn; the first cause and its SQLSTATE.
     */
    public static String of(Throwable error) {
        var text = new StringBuilder(error.getClass().getName());
        var frames = error.getStackTrace();
        if (frames.length > 0) {
            var frame = Arrays.stream(frames).filter(ErrorPlace::tells).findFirst().orElse(frames[0]);
            text.append(" at ").append(frame.getClassName()).append('.').append(frame.getMethodName())
                    .append(':').append(frame.getLineNumber());
        }
        var root = error;
        for (var cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof TemplateProcessingException template && template.getTemplateName() != null
                    && text.indexOf(" in ") < 0) {
                text.append(" in ").append(template.getTemplateName()).append(':').append(template.getLine());
            }
            root = cause;
        }
        if (root != error || root instanceof SQLException) {
            text.append(" (").append(root.getClass().getSimpleName());
            if (root instanceof SQLException sql && sql.getSQLState() != null) {
                text.append(' ').append(sql.getSQLState());
            }
            text.append(')');
        }
        return text.toString();
    }

    private static boolean tells(StackTraceElement frame) {
        var name = frame.getClassName();
        return name.startsWith(SITE) && !name.startsWith(AROUND_QUERIES) && !name.contains("$$")
                && !name.contains("Filter");
    }
}
