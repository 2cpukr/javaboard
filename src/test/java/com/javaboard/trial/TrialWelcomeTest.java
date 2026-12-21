package com.javaboard.trial;

import com.javaboard.initializer.admin.AdminPrompt;
import com.javaboard.initializer.admin.FirstAdminCommand;
import com.javaboard.service.admin.FirstAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The trial asks for the first administrator only while there is none, and shows the address; nothing otherwise. */
class TrialWelcomeTest {

    private final FirstAdminService admins = mock(FirstAdminService.class);
    private final FirstAdminCommand firstAdmin = mock(FirstAdminCommand.class);
    private final MockEnvironment settings = new MockEnvironment().withProperty("local.server.port", "8080");
    private final List<String> said = new ArrayList<>();
    private final AdminPrompt prompt = new AdminPrompt() {
        @Override
        public void say(String message) {
            said.add(message);
        }
    };

    private void run(String... args) {
        new TrialWelcome(new TrialMode(settings), admins, firstAdmin, prompt).run(new DefaultApplicationArguments(args));
    }

    @Test
    void asksWhileThereIsNoSuperAdministratorAndShowsTheAddress() {
        settings.setProperty(TrialMode.PROPERTY, "true");
        run();
        verify(firstAdmin).ask();
        assertThat(said).contains("사이트:       http://localhost:8080", "관리자 화면:  http://localhost:8080/admin/login");

        when(admins.hasSuperAdmin()).thenReturn(true);
        said.clear();
        run();
        verify(firstAdmin).ask();
        assertThat(said).contains("끄려면 Ctrl+C");
    }

    @Test
    void nothingOutsideTheTrialOrWithCreateAdmin() {
        run();
        settings.setProperty(TrialMode.PROPERTY, "true");
        run("--create-admin");
        verify(firstAdmin, never()).ask();
        assertThat(said).isEmpty();
    }
}
