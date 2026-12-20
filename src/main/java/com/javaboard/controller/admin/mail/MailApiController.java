package com.javaboard.controller.admin.mail;

import com.javaboard.dto.mail.EmailVerificationRequest;
import com.javaboard.dto.mail.MailServerRequest;
import com.javaboard.dto.mail.MailSubjectsRequest;
import com.javaboard.dto.mail.MailTestRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mail.MailAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(MailAdminService.MENU)
@RestController
@RequestMapping("/api/admin/mail")
@Tag(name = "Admin - Mail", description = "메일 설정 API (슈퍼 관리자)")
public class MailApiController {

    private final MailAdminService service;

    public MailApiController(MailAdminService service) {
        this.service = service;
    }

    @PutMapping(value = "/server", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "메일 서버 저장", description = "비운 값은 서버 환경설정을 씁니다. 비밀번호는 받지 않습니다(JAVABOARD_MAIL_PASSWORD). "
            + "바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다(값은 남기지 않음).")
    public void updateServer(@RequestBody MailServerRequest request) {
        service.updateServer(request);
    }

    @PutMapping(value = "/verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "가입 이메일 인증·양식 저장", description = "켜려면 메일 서버가 설정되어 있어야 합니다(400). 본문에는 {인증링크}가 있어야 합니다.")
    public void updateVerification(@RequestBody EmailVerificationRequest request) {
        service.updateVerification(request);
    }

    @PutMapping(value = "/subjects", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "다른 메일 제목 저장", description = "본인 확인 코드·아이디 찾기·비밀번호 재설정 메일 제목. 한 줄 150자까지, "
            + "{사이트이름}은 사이트 제목으로 바뀝니다. 바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다(값은 남기지 않음).")
    public void updateSubjects(@RequestBody MailSubjectsRequest request) {
        service.updateSubjects(request);
    }

    @PostMapping(value = "/test", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "테스트 메일 보내기", description = "메일 서버의 응답을 기다려, 실패하면 400으로 이유를 알려 줍니다. 10초에 한 번(429). "
            + "MAIL_TEST로 감사 기록됩니다(주소는 남기지 않음).")
    public void sendTest(@RequestBody MailTestRequest request) {
        service.sendTest(request.to());
    }
}
