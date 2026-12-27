package com.javaboard.security.turnstile;

import com.javaboard.exception.BusinessException;
import com.javaboard.exception.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * The Turnstile check for signing up in the member app, where administrators ask for it on the web's sign-up page
 * ({@link TurnstilePlace#REGISTER}). The app has no cookies to carry a {@link TurnstilePass}: a sign-up without a ticket
 * is refused with {@link ProblemCode#HUMAN_CHECK_REQUIRED}, the app shows {@value #PAGE} in a web view, and the ticket
 * that page hands over once Cloudflare agreed goes with the sign-up in the header {@value #HEADER}. A ticket is for the
 * same IP and {@value #MINUTES} minutes; it is signed ({@link TurnstileSignature}) and nothing is kept.
 */
@Component
public class AppHumanCheck {

    public static final String PAGE = TurnstileGate.CHALLENGE + "/app";
    public static final String HEADER = "X-Human-Ticket";
    static final long MINUTES = 10;

    private final TurnstileGate gate;
    private final TurnstileSettings settings;

    public AppHumanCheck(TurnstileGate gate, TurnstileSettings settings) {
        this.gate = gate;
        this.settings = settings;
    }

    /** Whether signing up needs the check now. */
    public boolean needed() {
        return gate.checks(TurnstilePlace.REGISTER);
    }

    /** Whether only a real pass counts, not one given while Cloudflare cannot answer. */
    public boolean strict() {
        return gate.strict(TurnstilePlace.REGISTER);
    }

    /** Refuses (403) a sign-up that needs the check and comes without a good ticket. */
    public void require(HttpServletRequest request) {
        if (needed() && !valid(request.getHeader(HEADER), request.getRemoteAddr())) {
            throw new Required();
        }
    }

    /** A ticket for who passed the check just now. */
    public String issue(HttpServletRequest request) {
        long until = Instant.now().plus(Duration.ofMinutes(MINUTES)).getEpochSecond();
        return until + "." + signature(until, request.getRemoteAddr());
    }

    private boolean valid(String ticket, String ip) {
        int dot = ticket == null ? -1 : ticket.indexOf('.');
        if (dot < 0) {
            return false;
        }
        try {
            long until = Long.parseLong(ticket.substring(0, dot));
            return until > Instant.now().getEpochSecond()
                    && TurnstileSignature.same(ticket.substring(dot + 1), signature(until, ip));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String signature(long until, String ip) {
        return TurnstileSignature.of(settings.secretKey(), "app|" + until + "|" + ip);
    }

    /** An app that knows {@link ProblemCode#HUMAN_CHECK_REQUIRED} shows the check; an older one shows this sentence. */
    private static final class Required extends BusinessException {
        Required() {
            super(HttpStatus.FORBIDDEN, "사람인지 확인한 뒤 가입할 수 있습니다. 앱을 새 버전으로 업데이트하거나 웹에서 가입해 주세요.");
        }

        @Override
        public String getCode() {
            return ProblemCode.HUMAN_CHECK_REQUIRED;
        }
    }
}
