package com.javaboard.controller.admin;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminHelpLinksTest {

    @Test
    void readsNameAndAddressPairsAndKeepsOnlyWebAddresses() {
        var links = AdminHelpLinks.parse("""
                매뉴얼|https://example.com/manual/,
                 FAQ | https://example.com/faq.md ,
                나쁨|javascript:alert(1),
                이름만,
                |https://example.com/no-name""");

        assertThat(links).containsExactly(new AdminHelpLinks.Link("매뉴얼", "https://example.com/manual/"),
                new AdminHelpLinks.Link("FAQ", "https://example.com/faq.md"));
        assertThat(AdminHelpLinks.parse("")).isEmpty();
        assertThat(AdminHelpLinks.parse(null)).isEmpty();
    }
}
