package com.javaboard.controller.admin.block;

import com.javaboard.dto.block.EmailDomainBlockAdminView;
import com.javaboard.dto.block.EmailDomainBlockRequest;
import com.javaboard.dto.block.EmailDomainBlockResult;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.block.EmailDomainBlockAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(EmailDomainBlockAdminService.MENU)
@RestController
@RequestMapping("/api/admin/email-domain-blocks")
@Tag(name = "Admin - Email Domain Blocks", description = "이메일 도메인 차단 API")
public class EmailDomainBlockApiController {

    private final EmailDomainBlockAdminService service;

    public EmailDomainBlockApiController(EmailDomainBlockAdminService service) {
        this.service = service;
    }

    /** How many members have an email of a domain. */
    public record Members(long count) {
    }

    @GetMapping(value = "/members", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "도메인을 쓰는 회원 수", description = "차단하기 전에 보는 수입니다. 하위 도메인도 세고 탈퇴한 회원은 세지 않습니다.")
    public Members members(@RequestParam String domain) {
        return new Members(service.membersUsing(domain));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "이메일 도메인 차단 등록", description = "회원이 가입·SNS 가입·내 정보에서 이 도메인(하위 도메인 포함)의 이메일을 "
            + "쓰지 못하게 합니다. 여러 개를 한 번에(최대 500개) 등록하고, 이미 등록된 도메인은 건너뜁니다. "
            + "CSRF 토큰이 필요하고 도메인마다 EMAIL_DOMAIN_BLOCK_CREATE로 감사 기록됩니다.")
    public EmailDomainBlockResult create(@Valid @RequestBody EmailDomainBlockRequest body) {
        return service.create(body);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "이메일 도메인 차단 수정", description = "도메인 하나, 사유, 차단 종료일을 바꿉니다. "
            + "CSRF 토큰이 필요하고 EMAIL_DOMAIN_BLOCK_UPDATE로 감사 기록됩니다.")
    public EmailDomainBlockAdminView update(@PathVariable Long id, @Valid @RequestBody EmailDomainBlockRequest body) {
        return service.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "이메일 도메인 차단 삭제", description = "CSRF 토큰이 필요하고 EMAIL_DOMAIN_BLOCK_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
