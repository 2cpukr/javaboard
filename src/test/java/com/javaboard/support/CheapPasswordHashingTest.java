package com.javaboard.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/** Test contexts hash with the cheapest bcrypt ({@link CheapPasswordHashing}); production keeps cost 10. */
class CheapPasswordHashingTest extends WebIntegrationTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void testContextsHashCheaplyAndStillMatchCostTenHashes() {
        assertThat(passwordEncoder.encode("cheap-1")).startsWith("$2a$04$");
        assertThat(passwordEncoder.matches("cheap-1",
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(10).encode("cheap-1"))).isTrue();
    }
}
