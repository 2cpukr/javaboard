package com.javaboard.controller.admin.presence;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.mcp.McpActiveCallers;
import com.javaboard.support.SqlLog;
import com.javaboard.support.WebIntegrationTest;
import com.javaboard.support.WithSqlCounts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The 현재 접속자 list reads the shown members' names in one query however many there are, and using the member app
 * writes the shared count once, not with every request. Usernames start with "cvq-".
 */
@WithSqlCounts
class CurrentVisitorListQueriesTest extends WebIntegrationTest {

    private static final String PASSWORD = "Visitors!pass1";

    @Autowired
    private McpActiveCallers mcpCallers;

    @Test
    void theListCostsTheSameWhateverItsRows() throws Exception {
        grantAllAdminMenus(members().admin("cvq-admin", PASSWORD, AdminRole.ADMIN));
        for (int i = 1; i <= 6; i++) {
            members().member("cvq-member" + i, PASSWORD, "접속쿼리" + i);
        }
        var admin = browser();
        login(admin, "cvq-admin", PASSWORD);
        mcpCallers.called(members().id("cvq-member1"), null, null, "");
        get(admin, "/admin/current-visitors");
        int one = fewest(() -> get(admin, "/admin/current-visitors"));
        for (int i = 2; i <= 6; i++) {
            mcpCallers.called(members().id("cvq-member" + i), null, null, "");
        }
        assertThat(fewest(() -> get(admin, "/admin/current-visitors"))).isLessThanOrEqualTo(one);
    }

    @Test
    void theAppsNextRequestWritesNoCount() throws Exception {
        SqlLog.Work home = () -> send(request("/api/v1/home").header("X-App-Platform", "android").GET());
        home.run();
        assertThat(SqlLog.during(home)).noneMatch(sql -> sql.contains("current_visitors"));
    }

    /** Background jobs run too, so the fewest of a few loads. */
    private static int fewest(SqlLog.Work work) throws Exception {
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            fewest = Math.min(fewest, SqlLog.during(work).size());
        }
        return fewest;
    }
}
