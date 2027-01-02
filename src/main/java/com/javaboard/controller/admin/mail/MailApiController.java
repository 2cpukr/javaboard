package com.javaboard.controller.admin.mail;

import com.javaboard.dto.mail.EmailVerificationRequest;
import com.javaboard.dto.mail.MailDraftRequest;
import com.javaboard.dto.mail.MailPreview;
import com.javaboard.dto.mail.MailServerRequest;
import com.javaboard.dto.mail.MailTemplateRequest;
import com.javaboard.dto.mail.MailTestRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.member.verification.MailPreviewService;
import com.javaboard.service.member.verification.MemberMailAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(MailAdminService.MENU)
@RestController
@RequestMapping("/api/admin/mail")
@Tag(name = "Admin - Mail", description = "메일 설정 API (최고 관리자)")
public class MailApiController {

    private final MailAdminService service;
    private final MemberMailAdminService memberMail;
    private final MailPreviewService previews;

    public MailApiController(MailAdminService service, MemberMailAdminService memberMail,
                             MailPreviewService previews) {
        this.previews = previews;
        this.service = service;
        this.memberMail = memberMail;
    }

    @PutMapping(value = "/server", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "메일 서버 저장", description = "쓸 서비스와 하루 한도, 다른 메일 서버, 메일에 들어가는 주소. 키와 비밀번호는 받지 않습니다(서버 환경설정). "
            + "바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다(값은 남기지 않음).")
    public void updateServer(@RequestBody MailServerRequest request) {
        service.updateServer(request);
    }

    @PutMapping(value = "/verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "가입 이메일 인증·양식 저장", description = "켜려면 메일 서버가 설정되어 있어야 합니다(400). 본문에는 {인증링크}가 있어야 합니다.")
    public void updateVerification(@RequestBody EmailVerificationRequest request) {
        memberMail.updateVerification(request);
    }

    @PutMapping(value = "/templates/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회원 안내 메일 저장", description = "본인 확인 코드(reauth)·아이디 찾기(find-username)·비밀번호 "
            + "재설정(password-reset)·새 SNS 연결(social-connect)·오래 안 온 회원 정리(idle, idle-writer) 메일의 제목(한 줄 150자)과 본문(텍스트 5000자, 그 메일의 필수 치환어 포함). "
            + "{사이트이름}은 사이트 제목으로 바뀝니다. 바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다(값은 남기지 않음).")
    public void updateTemplate(@PathVariable String id, @RequestBody MailTemplateRequest request) {
        memberMail.updateTemplate(id, request);
    }

    @PostMapping(value = "/templates/{id}/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "메일 미리보기", description = "저장하지 않은 제목·본문에 예시 값을 넣어 돌려줍니다(저장·발송 없음). "
            + "id는 회원 안내 메일의 id 또는 verification(가입 인증 메일). 저장할 수 없는 값이면 400")
    public MailPreview preview(@PathVariable String id, @RequestBody MailDraftRequest draft) {
        return previews.preview(id, draft);
    }

    @PostMapping(value = "/templates/{id}/test", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "미리보기 메일 보내기", description = "미리보기와 같은 메일을 to로 보냅니다. 응답·간격·감사 기록은 테스트 메일과 같습니다.")
    public void sendPreview(@PathVariable String id, @RequestBody MailDraftRequest draft) {
        previews.send(id, draft);
    }

    @PostMapping(value = "/test", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "테스트 메일 보내기", description = "메일 서버의 응답을 기다려, 실패하면 400으로 이유를 알려 줍니다. 10초에 한 번(429). "
            + "MAIL_TEST로 감사 기록됩니다(주소는 남기지 않음).")
    public void sendTest(@RequestBody MailTestRequest request) {
        service.sendTest(request.to(), request.service());
    }
}
