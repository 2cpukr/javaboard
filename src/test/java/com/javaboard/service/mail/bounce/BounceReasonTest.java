package com.javaboard.service.mail.bounce;

import com.javaboard.domain.mail.MailBounce;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** What the receiving servers answer, read as one of three reasons; an address is called unknown only when the answer says so. */
class BounceReasonTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            NO_ADDRESS    | smtp; 550-5.1.1 The email account that you tried to reach does not exist.
            NO_ADDRESS    | 550 5.1.10 RESOLVER.ADR.RecipientNotFound; Recipient not found by SMTP address lookup
            NO_ADDRESS    | 550 No such user here
            NO_ADDRESS    | 550 <a@example.test>: User unknown
            MAILBOX_FULL  | 452 4.2.2 The email account that you tried to reach is over quota.
            MAILBOX_FULL  | 552 Mailbox is full
            MAILBOX_FULL  | 552 user has exceeded storage quota
            UNDELIVERABLE | 550 5.7.1 Message rejected due to content
            UNDELIVERABLE | 550 5.2.1 The email account that you tried to reach is disabled.
            UNDELIVERABLE | The recipient's email provider sent a hard bounce message.
            UNDELIVERABLE | ''
            """)
    void readsTheAnswer(MailBounce reason, String answer) {
        assertThat(BounceReason.of(answer)).isEqualTo(reason);
    }
}
