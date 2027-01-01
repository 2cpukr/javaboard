package com.javaboard.service.mail;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

import java.net.ConnectException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The test mail's failure as administrators read it: what to do, and the server's own answer on the next line. */
class MailTestProblemTest {

    private static MailSendException refused(int code, String answer) {
        return new MailSendException(Map.of(new Object(), new SMTPSendFailedException("DATA", code, answer, null, null, null, null)));
    }

    @Test
    void theAnswersOfTheServicesAreExplained() {
        assertThat(MailTestProblem.of(MailProvider.RESEND, refused(550, "550 The example.com domain is not verified. Please, add and verify your domain")))
                .isEqualTo("example.com 도메인이 아직 Resend에서 확인되지 않았습니다. Resend의 Domains에 등록하고 \"Verified\"가 된 뒤 다시 보내 보세요.\n"
                        + "메일 서버의 답: 550 The example.com domain is not verified. Please, add and verify your domain");
        assertThat(MailTestProblem.of(MailProvider.RESEND, refused(550, "550 You can only send testing emails to your own email address (me@example.com).")))
                .startsWith("도메인을 등록하기 전에는 Resend에 가입할 때 쓴 내 메일 주소로만");
        assertThat(MailTestProblem.of(MailProvider.BREVO, new MailAuthenticationException(
                new AuthenticationFailedException("525 5.7.1 Unauthorized IP address")))).startsWith("Brevo가 이 서버의 IP를 아직 허락하지 않았습니다.")
                .endsWith("\n메일 서버의 답: 525 5.7.1 Unauthorized IP address");
        assertThat(MailTestProblem.of(MailProvider.RESEND, refused(451, "451 You have reached your daily email sending quota.")))
                .startsWith("Resend에서 보낼 수 있는 메일 수를 다 썼습니다.");
    }

    @Test
    void otherFailuresAreTheSameForEveryServer() throws Exception {
        var login = new MailAuthenticationException(new AuthenticationFailedException("535 Invalid login"));
        assertThat(MailTestProblem.of(MailProvider.BREVO, login)).startsWith("Brevo에 로그인하지 못했습니다. 서버 .env에 넣은 Brevo 키가");
        assertThat(MailTestProblem.of(MailProvider.OTHER, login)).startsWith("메일 서버에 로그인하지 못했습니다. 아이디와");
        assertThat(MailTestProblem.of(MailProvider.OTHER, new MailSendException("Mail server connection failed",
                new MessagingException("Couldn't connect", new ConnectException("Connection refused")))))
                .isEqualTo("메일 서버에 접속하지 못했습니다. 서버 주소와 포트를 확인하세요. 서버에서 밖으로 나가는 메일 포트가 막혀 있지 않은지 확인하세요.\n"
                        + "자세한 오류: Connection refused");
        var nobody = new SMTPAddressFailedException(new InternetAddress("a@example.test"), "RCPT TO", 550, "550 5.1.1 no such user");
        assertThat(MailTestProblem.of(MailProvider.OTHER, new MailSendException(Map.of(new Object(),
                new SMTPSendFailedException("RCPT TO", 550, "550 refused", nobody, null, null, null)))))
                .startsWith("메일 서버가 받을 주소를 받아 주지 않았습니다.").contains("\n메일 서버의 답: 550 ");
        assertThat(MailTestProblem.of(MailProvider.OTHER, refused(554, "554 " + "x".repeat(900)))).startsWith("메일을 보내지 못했습니다.\n")
                .hasSizeLessThan(400);
    }
}
