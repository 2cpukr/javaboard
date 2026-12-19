package com.javaboard.db.migration;

import com.javaboard.service.footer.FooterExtras;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** An existing site keeps its footer: the policy links that were fixed in code go in front of its own links. */
class V66FooterPolicyLinksTest {

    @Test
    void thePolicyLinksGoInFrontOfTheSitesOwn() {
        assertThat(V66__Footer_policy_links.migrated("")).isEqualTo(FooterExtras.DEFAULT_LINKS);
        assertThat(V66__Footer_policy_links.migrated("법적고지 | /boards/notice/2"))
                .isEqualTo(FooterExtras.DEFAULT_LINKS + "\n법적고지 | /boards/notice/2");
    }

    @Test
    void aSiteThatAlreadyLinksARefusalDoesNotGetASecond() {
        assertThat(V66__Footer_policy_links.migrated("이메일주소무단수집거부 | /boards/notice/3"))
                .isEqualTo("이용약관 | /policies/terms\n**개인정보처리방침** | /policies/privacy\n이메일주소무단수집거부 | /boards/notice/3");
    }
}
