package com.javaboard.initializer.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.admin.AdminProfiles;
import com.javaboard.service.admin.FirstAdminService;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberAccountRules;
import com.javaboard.service.member.NicknameLengthLimit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@code --create-admin}: the first super administrator only, from typed answers that follow the account rules. */
class FirstAdminCommandTest {

    private final AdminUserRepository admins = mock(AdminUserRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AccountService accounts = mock(AccountService.class);
    private final NicknameLengthLimit nicknameLength = mock(NicknameLengthLimit.class);
    private final FirstAdminService service = new FirstAdminService(admins, users, encoder, accounts, new AdminProfiles(
            mock(UserProfileRepository.class), accounts, new MemberAccountRules(accounts, null, null, null, nicknameLength, java.util.List.of())));
    private Scripted prompt;

    @BeforeEach
    void noAdminYet() {
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        when(nicknameLength.fits(any())).thenReturn(true);
        when(accounts.nicknameFree(any())).thenReturn(true);
    }

    private FirstAdminCommand command(String... answers) {
        prompt = new Scripted(answers);
        return new FirstAdminCommand(service, prompt);
    }

    private static int run(FirstAdminCommand command, String... args) {
        command.run(new DefaultApplicationArguments(args));
        return command.getExitCode();
    }

    @Test
    void makesTheFirstSuperAdministratorFromTheAnswers() {
        var command = command(" Admin1 ", " 운영팀장 ", "S3cure!pass", "S3cure!pass");
        assertThat(run(command, "--create-admin")).isZero();

        var user = ArgumentCaptor.forClass(User.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getUsername()).isEqualTo("admin1");
        assertThat(encoder.matches("S3cure!pass", user.getValue().getPasswordHash())).isTrue();
        // The nickname is saved with the account; the email is left for the admin screen.
        verify(accounts).createProfile(user.getValue(), "운영팀장", null);
        var admin = ArgumentCaptor.forClass(AdminUser.class);
        verify(admins).save(admin.capture());
        assertThat(admin.getValue().getAdminRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(prompt.said).last().asString().contains("'admin1'", "/admin/login");
        assertThat(String.join("\n", prompt.said)).doesNotContain("S3cure!pass");
        assertThat(prompt.secrets).isEqualTo(2);
    }

    @Test
    void makesNothingWhenASuperAdministratorExistsAndDoesNotEndAsAFailure() {
        when(admins.existsByAdminRole(AdminRole.SUPER_ADMIN)).thenReturn(true);
        var command = command();
        assertThat(run(command, "--create-admin")).isZero();
        assertThat(prompt.said).singleElement().asString().contains("최고 관리자가 이미 있어");
        verify(users, never()).save(any());
        assertThatThrownBy(() -> service.create("admin2", "운영팀장", "S3cure!pass")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void asksAgainForAWrongAnswerAndStopsAfterThreeTries() {
        when(users.existsByUsername("taken")).thenReturn(true);
        when(accounts.nicknameFree("쓰는이름")).thenReturn(false);
        var command = command("x", "taken", "admin1", "Admin1", "쓰는이름", "운영팀장", "short", "short", "S3cure!pass", "Other!pass1", "S3cure!pass", "S3cure!pass");
        assertThat(run(command, "--create-admin")).isZero();
        assertThat(prompt.said).anyMatch(line -> line.startsWith("아이디는"))
                .contains("이미 있는 아이디입니다.", MemberAccountRules.NICKNAME_IS_USERNAME, AccountService.NICKNAME_TAKEN,
                        "비밀번호 확인이 일치하지 않습니다.")
                .anyMatch(line -> line.startsWith("비밀번호는"));

        var failing = command("x", "y", "z");
        assertThat(run(failing, "--create-admin")).isEqualTo(1);
        assertThat(prompt.said).last().asString().contains("3번 틀려");
    }

    @Test
    void stopsWhenTheInputEndsAndDoesNothingWithoutTheOption() {
        assertThat(run(command("admin1"), "--create-admin")).isEqualTo(1);
        assertThat(prompt.said).last().asString().contains("입력이 끝나");

        assertThat(run(command(), "--server.port=8080")).isZero();
        assertThat(prompt.said).isEmpty();
        verify(users, never()).save(any());
        assertThat(FirstAdminCommand.requested(new String[] {"--create-admin"})).isTrue();
        assertThat(FirstAdminCommand.requested(new String[] {})).isFalse();
    }

    /** bootRun and piped input: Gradle drew its progress over a question that did not end its line. */
    @Test
    void withoutATerminalEachQuestionIsALineOfItsOwn() {
        var in = System.in;
        var out = System.out;
        var shown = new ByteArrayOutputStream();
        try {
            System.setIn(new ByteArrayInputStream("admin1\nS3cure!pass\n".getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(shown, true, StandardCharsets.UTF_8));
            var plain = new AdminPrompt();
            assertThat(plain.line("아이디: ")).isEqualTo("admin1");
            assertThat(plain.secret("비밀번호: ")).isEqualTo("S3cure!pass");
            assertThatThrownBy(() -> plain.line("더: ")).isInstanceOf(AdminPrompt.EndOfInput.class);
        } finally {
            System.setIn(in);
            System.setOut(out);
        }
        assertThat(shown.toString(StandardCharsets.UTF_8).lines()).containsExactly("아이디:", "비밀번호:", "더:");
    }

    /** Answers given in order; the end of them is the end of the input. */
    private static class Scripted extends AdminPrompt {
        private final Deque<String> answers;
        private final List<String> said = new ArrayList<>();
        private int secrets;

        Scripted(String... answers) {
            this.answers = new ArrayDeque<>(List.of(answers));
        }

        @Override
        public void say(String message) {
            said.add(message);
        }

        @Override
        public String line(String label) {
            if (answers.isEmpty()) {
                throw new EndOfInput();
            }
            return answers.poll();
        }

        @Override
        public String secret(String label) {
            secrets++;
            return line(label);
        }
    }
}
