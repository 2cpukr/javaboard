package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailFailure;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Why a test mail failed in plain Korean with what to do about it, and on a second line what the server answered
 * (사용자 결정 2027-01-01): first the answers of Resend and Brevo that are known, otherwise by {@link MailFailure}.
 */
final class MailTestProblem {

    private static final int MAX_ANSWER = 300;
    private static final Pattern UNVERIFIED = Pattern.compile("([\\p{L}\\p{N}.-]+\\.[\\p{L}\\p{N}-]+) domain is not verified", Pattern.CASE_INSENSITIVE);
    /** A server's answer: its reply code and words. */
    private static final Pattern REPLY = Pattern.compile("(?<![\\w.:])[245]\\d\\d[ -].+");

    private MailTestProblem() {
    }

    /** {@code provider}: the one the mail was to go through; {@code error}: what sending threw. */
    static String of(MailProvider provider, RuntimeException error) {
        var failure = MailFailures.of(error).failure();
        var reason = reason(error);
        var reply = REPLY.matcher(reason);
        var answer = reply.find() ? "메일 서버의 답: " + reply.group() : "자세한 오류: " + reason;
        return help(provider, failure, reason) + "\n" + (answer.length() > MAX_ANSWER ? answer.substring(0, MAX_ANSWER) + "…" : answer);
    }

    private static String help(MailProvider provider, MailFailure failure, String reason) {
        var name = provider.service() ? provider.label() : "메일 서버";
        var said = reason.toLowerCase(Locale.ROOT);
        var unverified = UNVERIFIED.matcher(reason);
        if (unverified.find()) {
            return unverified.group(1) + " 도메인이 아직 " + name + "에서 확인되지 않았습니다. " + name
                    + "의 Domains에 등록하고 \"Verified\"가 된 뒤 다시 보내 보세요.";
        }
        if (said.contains("testing emails to your own")) {
            return "도메인을 등록하기 전에는 " + name + "에 가입할 때 쓴 내 메일 주소로만 시험할 수 있습니다. " + name
                    + "의 Domains에 도메인을 등록하세요.";
        }
        if (said.contains("unauthorized ip")) {
            return name + "가 이 서버의 IP를 아직 허락하지 않았습니다. " + name + "의 Security에서 Authorized IPs에 서버 IP를 넣으세요.";
        }
        if (said.contains("quota")) {
            return name + "에서 보낼 수 있는 메일 수를 다 썼습니다. 한도가 다시 찬 뒤 보내 보세요.";
        }
        return switch (failure) {
            case LOGIN -> provider.service() ? name + "에 로그인하지 못했습니다. 서버 .env에 넣은 " + name + " 키가 맞는지 확인하고 재시작하세요."
                    : "메일 서버에 로그인하지 못했습니다. 아이디와 서버 .env의 비밀번호를 확인하세요.";
            case CONNECT -> name + "에 접속하지 못했습니다. " + (provider.service() ? "" : "서버 주소와 포트를 확인하세요. ")
                    + "서버에서 밖으로 나가는 메일 포트가 막혀 있지 않은지 확인하세요.";
            case SENDER -> name + "가 보내는 주소를 받아 주지 않았습니다. 보내는 주소가 " + name + "에 등록되어 있는지 확인하세요.";
            case RECIPIENT -> name + "가 받을 주소를 받아 주지 않았습니다. 주소를 다시 확인하세요.";
            default -> "메일을 보내지 못했습니다.";
        };
    }

    /** The innermost cause on one line (SMTP servers answer in plain words; no password is ever in it). */
    private static String reason(Throwable error) {
        var cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage().replaceAll("\\s+", " ")
                .replaceAll("[;, ]*nested exception is:? *", " ").strip();
    }
}
