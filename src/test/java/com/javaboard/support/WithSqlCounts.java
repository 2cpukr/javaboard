package com.javaboard.support;

import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Every SQL statement recorded ({@link SqlLog}) and Hibernate's statistics on, for tests that count queries or check
 * the columns a page reads; test classes with it and no other settings share one context (design review 07, T03).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
public @interface WithSqlCounts {
}
