package com.javaboard.controller.admin.errorlog;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.errorlog.ErrorLogQueryService;
import com.javaboard.service.member.LogPersonalViewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@AdminMenu(ErrorLogQueryService.MENU)
@RestController
@RequestMapping("/api/admin/error-logs")
@Tag(name = "Admin - Error Logs", description = "오류 기록 API")
public class ErrorLogApiController {

    private final ErrorLogQueryService service;
    private final LogPersonalViewService personal;

    public ErrorLogApiController(ErrorLogQueryService service, LogPersonalViewService personal) {
        this.service = service;
        this.personal = personal;
    }

    @GetMapping(value = "/{id}/stack-trace", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "스택 트레이스", description = "서버 오류 한 건의 스택 트레이스를 돌려줍니다(목록에는 없고, 펼칠 때 읽음). "
            + "없는 기록은 404, 보관하지 않은 경우 빈 문자열입니다.")
    public Map<String, String> stackTrace(@PathVariable Long id) {
        return Map.of("stackTrace", service.stackTrace(id));
    }

    @PostMapping(value = "/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "서버 오류의 개인정보 보기", description = "목록이 가린 닉네임과 IP를 그대로 돌려줍니다. 관리자 감사 로그에 남고 "
            + "볼 수 있는 수를 셉니다(넘으면 429).")
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(ErrorLogQueryService.MENU, id, service::personal);
    }

    @PostMapping(value = "/not-found/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "없는 주소·권한 없음 기록의 개인정보 보기", description = "목록이 가린 IP를 그대로 돌려줍니다. 관리자 감사 로그에 남고 "
            + "볼 수 있는 수를 셉니다(넘으면 429).")
    public LogPersonal notFoundPersonal(@PathVariable Long id) {
        return personal.show(ErrorLogPageAdminController.NOT_FOUND, id, service::notFoundPersonal);
    }
}
