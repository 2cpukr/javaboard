package com.javaboard.controller.admin.attacklog;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attacklog.AttackLogQueryService;
import com.javaboard.service.member.LogPersonalViewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(AttackLogQueryService.MENU)
@RestController
@RequestMapping("/api/admin/attack-logs")
@Tag(name = "Admin - Attack Logs", description = "공격 시도 API")
public class AttackLogApiController {

    private final AttackLogQueryService attacks;
    private final LogPersonalViewService personal;

    public AttackLogApiController(AttackLogQueryService attacks, LogPersonalViewService personal) {
        this.attacks = attacks;
        this.personal = personal;
    }

    @PostMapping(value = "/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "공격 시도의 개인정보 보기", description = "목록이 가린 IP를 그대로 돌려줍니다. 관리자 감사 로그에 남고 "
            + "볼 수 있는 수를 셉니다(넘으면 429).")
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(AttackLogQueryService.MENU, id, attacks::personal);
    }
}
