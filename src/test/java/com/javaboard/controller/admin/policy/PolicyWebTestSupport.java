package com.javaboard.controller.admin.policy;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.repository.policy.PolicyDraftRepository;
import com.javaboard.repository.policy.PolicyVersionRepository;
import com.javaboard.service.policy.PolicyDocuments;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpResponse;

/** Writing policy documents through the admin API: saving a draft, publishing it, and reading the public page. */
abstract class PolicyWebTestSupport extends AdminWebTestSupport {

    protected static final String API = "/api/admin/policies/";
    protected static final String ADMIN = "test-admin";

    @Autowired
    protected PolicyDocuments documents;

    @Autowired
    protected PolicyDraftRepository drafts;

    @Autowired
    protected PolicyVersionRepository versions;

    @AfterEach
    void clearPolicies() {
        drafts.deleteAll();
        versions.deleteAll();
        for (var document : documents.all()) {
            restoreSetting(document.settingKey(), document.initialText());
            auditRepository.deleteAll(auditLogsFor(document.id()));
        }
    }

    protected HttpResponse<String> save(String username, String id, String content) throws IOException, InterruptedException {
        return sendJson("PUT", API + id, username, "test-password", "{\"content\":" + json(content) + "}");
    }

    /** Publishes the saved draft at once ({@code day} null) or from {@code day} ({@code yyyy-MM-dd}). */
    protected HttpResponse<String> publish(String id, String day) throws IOException, InterruptedException {
        return sendJson("POST", API + id + "/publish", ADMIN, "test-password",
                day == null ? "{}" : "{\"effectiveDate\":\"" + day + "\"}");
    }

    /** Fixes a typo: {@code content} is the official text as corrected. */
    protected HttpResponse<String> fixTypo(String id, String content) throws IOException, InterruptedException {
        return sendJson("POST", API + id + "/typo", ADMIN, "test-password", "{\"content\":" + json(content) + "}");
    }

    protected HttpResponse<String> call(String method, String path) throws IOException, InterruptedException {
        return sendJson(method, API + path, ADMIN, "test-password", "{}");
    }

    protected String page(String path) throws IOException, InterruptedException {
        return send(htmlRequest(path).GET()).body();
    }

    private static String json(String text) {
        var out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                default -> out.append(c);
            }
        }
        return out.append('"').toString();
    }
}
