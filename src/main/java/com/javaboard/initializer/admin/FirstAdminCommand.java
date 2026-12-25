package com.javaboard.initializer.admin;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.service.admin.FirstAdminService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * {@code java -jar javaboard.jar --create-admin}: asks for the first super administrator's username, nickname and password
 * (the password twice, not shown) and makes the account, after the migrations and the other initializers have run.
 * Nothing comes from the command line, so the password stays out of the shell history. When a super administrator
 * already exists it makes nothing and ends with 0: there is one, and Gradle would show any other code as a failed build.
 * {@code JavaboardApplication.main} starts the app without its web server for this and exits with {@link #getExitCode()}.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class FirstAdminCommand implements ApplicationRunner, ExitCodeGenerator {

    public static final String OPTION = "create-admin";
    static final int TRIES = 3;

    private final FirstAdminService service;
    private final AdminPrompt prompt;
    private int exitCode;

    public FirstAdminCommand(FirstAdminService service, AdminPrompt prompt) {
        this.service = service;
        this.prompt = prompt;
    }

    /** Whether these program arguments ask for this command. */
    public static boolean requested(String[] args) {
        return Arrays.asList(args).contains("--" + OPTION);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption(OPTION)) {
            return;
        }
        try {
            exitCode = createAdmin() ? 0 : 1;
        } catch (AdminPrompt.EndOfInput e) {
            prompt.say("입력이 끝나 만들지 않았습니다.");
            exitCode = 1;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }

    /** Whether there is a super administrator now: made here, or there already. */
    private boolean createAdmin() {
        if (service.hasSuperAdmin()) {
            prompt.say("최고 관리자가 이미 있어 만들지 않았습니다. 관리자는 관리자 화면 \"관리자 관리\"에서 더하세요.");
            return true;
        }
        prompt.say("첫 최고 관리자를 만듭니다.");
        Optional<String> username = ask(() -> prompt.line("아이디: "), service::usernameProblem);
        if (username.isEmpty()) {
            return false;
        }
        Optional<String> nickname = ask(() -> prompt.line("닉네임(글과 댓글에 보이는 이름): "),
                value -> service.nicknameProblem(value, username.get()));
        if (nickname.isEmpty()) {
            return false;
        }
        Optional<String> password = ask(this::newPassword, value -> value.isEmpty()
                ? Optional.of(AccountRules.PASSWORD_CONFIRM_MESSAGE) : service.passwordProblem(value));
        if (password.isEmpty()) {
            return false;
        }
        String made = service.create(username.get(), nickname.get(), password.get());
        prompt.say("최고 관리자 '" + made + "'을(를) 만들었습니다. /admin/login 에서 로그인하세요.");
        return true;
    }

    /** The password typed twice, or "" when the two differ. */
    private String newPassword() {
        String first = prompt.secret("비밀번호: ");
        String again = prompt.secret("비밀번호 확인: ");
        return first.equals(again) ? first : "";
    }

    private Optional<String> ask(Supplier<String> read, Function<String, Optional<String>> problem) {
        for (int i = 0; i < TRIES; i++) {
            String value = read.get();
            Optional<String> wrong = problem.apply(value);
            if (wrong.isEmpty()) {
                return Optional.of(value);
            }
            prompt.say(wrong.get());
        }
        prompt.say(TRIES + "번 틀려 만들지 않았습니다.");
        return Optional.empty();
    }
}
