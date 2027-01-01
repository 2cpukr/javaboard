package com.javaboard.controller.admin.block;

import com.javaboard.dto.block.IpBlockAdminView;
import com.javaboard.dto.block.IpBlockReasonsRequest;
import com.javaboard.dto.block.IpBlockRequest;
import com.javaboard.dto.block.ProtectedAddressesRequest;
import com.javaboard.dto.block.RecordedAddressBlockRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.block.IpBlockAdminService;
import com.javaboard.service.block.IpBlockReasonsAdminService;
import com.javaboard.service.block.ProtectedAddressAdminService;
import com.javaboard.service.block.RecordedAddressBlocks;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(IpBlockAdminService.MENU)
@RestController
@RequestMapping("/api/admin/ip-blocks")
@Tag(name = "Admin - IP Blocks", description = "IP 차단 API")
public class IpBlockApiController {

    private final IpBlockAdminService service;
    private final RecordedAddressBlocks recorded;
    private final ProtectedAddressAdminService protectedAddresses;
    private final IpBlockReasonsAdminService reasons;

    public IpBlockApiController(IpBlockAdminService service, RecordedAddressBlocks recorded,
                                ProtectedAddressAdminService protectedAddresses, IpBlockReasonsAdminService reasons) {
        this.service = service;
        this.recorded = recorded;
        this.protectedAddresses = protectedAddresses;
        this.reasons = reasons;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "IP 차단 등록", description = "IPv4 주소 또는 대역(/8~/32)을 공개 화면에서 차단합니다(관리자 화면은 제외). "
            + "같은 대역은 한 번만(409), 차단하면 안 되는 IP가 든 대역은 거부(409). CSRF 토큰이 필요하고 IP_BLOCK_CREATE로 감사 기록됩니다.")
    public IpBlockAdminView create(@Valid @RequestBody IpBlockRequest body, HttpServletRequest request) {
        return service.create(body, request.getRemoteAddr());
    }

    @PostMapping(value = "/recorded", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "기록의 IP 차단", description = "IP를 가려 보여 주는 기록 화면(오류 기록 404, AI 연결)의 한 줄에 있는 IP를 차단합니다. "
            + "그 화면을 볼 수 있어야 하고 주소는 돌려주지 않습니다. CSRF 토큰이 필요하고 IP_BLOCK_CREATE로 감사 기록됩니다.")
    public void createRecorded(@Valid @RequestBody RecordedAddressBlockRequest body, HttpServletRequest request) {
        recorded.block(body.menu(), body.id(), request.getRemoteAddr());
    }

    @PutMapping(value = "/protected", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "차단하면 안 되는 IP 저장", description = "한 줄에 하나씩 주소 또는 대역(/8~/32), 뒤에 한 칸 띄우고 사유(선택, 50자). 이 IP는 차단에 등록되지 않습니다(스로틀링은 그대로). "
            + "지금 차단 중인 IP면 409. CSRF 토큰이 필요하고 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void updateProtected(@RequestBody ProtectedAddressesRequest body) {
        protectedAddresses.update(body.addresses());
    }

    @PutMapping(value = "/reasons", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "고를 차단 사유 저장", description = "IP를 차단할 때 눌러서 고르는 사유를 한 줄에 하나씩(20개, 30자까지). "
            + "이미 차단한 IP의 사유는 바뀌지 않습니다. CSRF 토큰이 필요하고 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void updateReasons(@RequestBody IpBlockReasonsRequest body) {
        reasons.update(body.reasons());
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "IP 차단 수정", description = "주소·대역, 사유, 차단 종료일을 바꿉니다. CSRF 토큰이 필요하고 IP_BLOCK_UPDATE로 감사 기록됩니다.")
    public IpBlockAdminView update(@PathVariable Long id, @Valid @RequestBody IpBlockRequest body, HttpServletRequest request) {
        return service.update(id, body, request.getRemoteAddr());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "IP 차단 삭제", description = "CSRF 토큰이 필요하고 IP_BLOCK_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
