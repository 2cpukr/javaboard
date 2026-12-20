package com.javaboard.security;

import com.javaboard.repository.errorlog.ServerErrorRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Requests that used to end in a server error (500, with an error record and an administrator alert) though the fault
 * was the request's own (security review 2026-12-20).
 */
class RequestFaultTest extends WebIntegrationTest {

    @Autowired
    private ServerErrorRepository errors;

    @Test
    void bracesInTheChallengePagesNextAreNotVariables() throws Exception {
        long before = errors.count();
        var response = send(htmlRequest("/challenge?next=/%7Bx%7D"));
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location").orElseThrow()).endsWith("/{x}");
        assertThat(errors.count()).isEqualTo(before);
    }

    @Test
    void aQueryThatCannotBeDecodedIsABadRequest() throws Exception {
        long before = errors.count();
        assertThat(send(htmlRequest("/search?q=%ff%fe")).statusCode()).isEqualTo(400);
        assertThat(errors.count()).isEqualTo(before);
    }

    @Test
    void aSessionAttributeAddedTwiceAtOnceIsAConflictNotAServerError() {
        assertThat(UncaughtErrorFilter.requestFault(new DuplicateKeyException(
                "INSERT INTO SPRING_SESSION_ATTRIBUTES (SESSION_PRIMARY_ID, ATTRIBUTE_NAME, ATTRIBUTE_BYTES)"))).isEqualTo(409);
        assertThat(UncaughtErrorFilter.requestFault(new DuplicateKeyException("insert into articles"))).isZero();
        assertThat(UncaughtErrorFilter.requestFault(new IllegalStateException("anything else"))).isZero();
    }
}
