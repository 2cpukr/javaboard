package com.javaboard.service.system;

import org.junit.jupiter.api.Test;
import org.thymeleaf.exceptions.TemplateProcessingException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** Errors that the database or a template throws from the same library code are told apart, without their messages. */
class ErrorPlaceTest {

    @Test
    void theSiteCodeAndTheFirstCauseNameTheError() {
        var missing = failing("com.javaboard.service.board.BoardService", new SQLException("relation boards for a@b.c", "42P01"));
        var denied = failing("com.javaboard.service.board.BoardService", new SQLException("denied", "42501"));
        var elsewhere = failing("com.javaboard.service.poll.PollService", new SQLException("relation polls", "42P01"));

        assertThat(ErrorPlace.of(missing)).isEqualTo("java.lang.IllegalStateException at "
                + "com.javaboard.service.board.BoardService.find:7 (SQLException 42P01)");
        assertThat(ErrorPlace.of(denied)).isNotEqualTo(ErrorPlace.of(missing)).endsWith("(SQLException 42501)");
        assertThat(ErrorPlace.of(elsewhere)).contains("PollService.find:7");
    }

    @Test
    void withoutSiteCodeItIsWhereItWasThrownAndATemplateIsNamed() {
        var drawing = new TemplateProcessingException("bad value secret", "board/list", 12, 3);
        drawing.setStackTrace(new StackTraceElement[]{new StackTraceElement("org.thymeleaf.Engine", "process", "Engine.java", 5),
                new StackTraceElement("com.javaboard.security.UserAgentFilter", "doFilterInternal", "UserAgentFilter.java", 9)});
        assertThat(ErrorPlace.of(drawing)).isEqualTo(
                "org.thymeleaf.exceptions.TemplateProcessingException at org.thymeleaf.Engine.process:5 in board/list:12");
    }

    /** As Spring and Hibernate throw it: library code on top, the query watch, then the service. */
    private static Exception failing(String service, SQLException cause) {
        var error = new IllegalStateException("could not run a query", cause);
        error.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("org.springframework.jdbc.Translator", "translate", "Translator.java", 1),
                new StackTraceElement("com.javaboard.config.StatementWatch$Watched", "run", "StatementWatch.java", 2),
                new StackTraceElement(service + "$$SpringCGLIB$$0", "find", "<generated>", -1),
                new StackTraceElement(service, "find", "Service.java", 7)});
        return error;
    }
}
