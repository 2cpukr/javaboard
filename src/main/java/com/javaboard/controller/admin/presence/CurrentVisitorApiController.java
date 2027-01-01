package com.javaboard.controller.admin.presence;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.member.LogPersonalViewService;
import com.javaboard.service.online.CurrentVisitorList;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(CurrentVisitorList.MENU)
@RestController
@RequestMapping("/api/admin/current-visitors")
@Tag(name = "Admin - Current Visitors", description = "현재 접속자 API")
public class CurrentVisitorApiController {

    private final CurrentVisitorList visitors;
    private final LogPersonalViewService personal;

    public CurrentVisitorApiController(CurrentVisitorList visitors, LogPersonalViewService personal) {
        this.visitors = visitors;
        this.personal = personal;
    }

    @PostMapping(value = "/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "현재 접속자의 개인정보 보기", description = "목록이 가린 닉네임이나 IP를 그대로 돌려줍니다. 관리자 감사 로그에 "
            + "남고 볼 수 있는 수를 셉니다(넘으면 429). 접속 시간이 지난 줄은 404입니다.")
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show(CurrentVisitorList.MENU, id, visitors::personal);
    }
}
