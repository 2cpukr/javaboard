package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.service.settings.SiteSettingService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

/**
 * Error answers that need a failing service or repository. The spy beans give this class a Spring context of its own,
 * so only the tests that need them live here.
 */
class SiteSettingErrorHandlingTest extends AdminWebTestSupport {

    /** The audit repository bean as a spy, to make audit writes fail. */
    @MockitoSpyBean
    private AdminAuditLogRepository auditRepositorySpy;

    @MockitoSpyBean
    private SiteSettingService service;

    @Test
    void auditFailureRollsBackTheSettingUpdate() throws Exception {
        String key = TEST_KEY;
        restoreSetting(key, "before");
        try {
            doThrow(new IllegalStateException("audit storage failed")).when(auditRepository)
                    .save(argThat(log -> log != null && key.equals(log.getTargetId())));

            var response = put("test-admin", """
                    {"settingKey":"footer.text","settingValue":"after"}
                    """, true);

            assertProblem(response, 500, "서버 내부 오류가 발생했습니다.");
            assertThat(repository.findById(key).orElseThrow().getSettingValue()).isEqualTo("before");
            assertThat(auditLogsFor(key)).isEmpty();
        } finally {
            restoreSetting(key, "");
        }
    }

    @Test
    void integrityViolationReturnsConflictWithoutInternalDetails() throws Exception {
        var request = new SiteSettingUpdateRequest(TEST_KEY, "value");
        doThrow(new DataIntegrityViolationException("internal constraint name"))
                .when(service).updateSetting(request);

        var response = put("test-admin", """
                {"settingKey":"footer.text","settingValue":"value"}
                """, true);

        assertProblem(response, 409, "데이터 무결성 제약조건 위반 또는 동시성 충돌이 발생했습니다.");
        assertThat(response.body()).doesNotContain("internal constraint name");
    }

    @Test
    void unexpectedExceptionReturnsInternalServerErrorWithoutInternalDetails() throws Exception {
        doThrow(new IllegalStateException("internal failure detail")).when(service).findAll();

        var response = get(PATH, "test-admin");

        assertProblem(response, 500, "서버 내부 오류가 발생했습니다.");
        assertThat(response.body()).doesNotContain("internal failure detail", "IllegalStateException");
    }

    @Test
    void securityExceptionFromMvcStillUsesSpringSecurity() throws Exception {
        doThrow(new AccessDeniedException("denied")).when(service).findAll();

        assertProblem(get(PATH, "test-admin"), 403, "요청에 대한 접근이 거부되었습니다.");
    }
}
