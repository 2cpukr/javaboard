package com.javaboard.trial;

import com.javaboard.initializer.admin.AdminPrompt;
import com.javaboard.initializer.admin.FirstAdminCommand;
import com.javaboard.service.admin.FirstAdminService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * The trial's start ({@link TrialMode}): asks for the first super administrator while there is none
 * ({@link FirstAdminCommand}'s questions), then shows the site's address. Nothing outside the trial.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class TrialWelcome implements ApplicationRunner {

    private final TrialMode trial;
    private final FirstAdminService admins;
    private final FirstAdminCommand firstAdmin;
    private final AdminPrompt prompt;

    public TrialWelcome(TrialMode trial, FirstAdminService admins, FirstAdminCommand firstAdmin, AdminPrompt prompt) {
        this.trial = trial;
        this.admins = admins;
        this.firstAdmin = firstAdmin;
        this.prompt = prompt;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!trial.enabled() || args.containsOption(FirstAdminCommand.OPTION)) {
            return;
        }
        if (!admins.hasSuperAdmin()) {
            firstAdmin.ask();
        }
        prompt.say("");
        prompt.say("사이트:       " + trial.siteUrl());
        prompt.say("관리자 화면:  " + trial.siteUrl() + "/admin/login");
        prompt.say("끄려면 Ctrl+C");
    }
}
