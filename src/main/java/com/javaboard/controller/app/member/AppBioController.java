package com.javaboard.controller.app.member;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppBioView;
import com.javaboard.dto.app.AppSignatureView;
import com.javaboard.dto.member.BioForm;
import com.javaboard.dto.member.SignatureForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.MemberBioLimit;
import com.javaboard.service.member.MemberSignatureLimit;
import com.javaboard.service.member.MemberBioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Member profiles and signatures in the app, with the web's rules ({@link MemberBioService}): the member's own profile
 * text and whether it is public, their signature (shown under their posts, {@code authorSignature}), and another
 * member's profile by public id (empty {@code parts} when private or not written; open to
 * everyone like the posts it is shown under). While an administrator has not switched profiles on
 * ({@code member.bio_enabled}) every one of them is 404, as on the web.
 */
@RestController
@Tag(name = "App - My page", description = "회원 앱: 내 정보, 프로필")
public class AppBioController {

    public static final String MEMBER_PROFILE_PATH = "/api/v1/members/*/profile";

    private final MemberBioService bios;
    private final MemberBioLimit limit;
    private final MemberSignatureLimit signatureLimit;
    private final CheckedForms forms;

    public AppBioController(MemberBioService bios, MemberBioLimit limit, MemberSignatureLimit signatureLimit,
                            CheckedForms forms) {
        this.bios = bios;
        this.limit = limit;
        this.signatureLimit = signatureLimit;
        this.forms = forms;
    }

    @GetMapping(value = "/api/v1/me/bio", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 프로필 글", description = "안 썼으면 빈 글·비공개. rich면 웹편집기로 쓴 글. 관리자가 프로필을 켜지 않았으면 404(앱은 프로필 칸을 숨김)")
    public AppBioView mine(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireEnabled();
        return view(principal.getUserId());
    }

    @PutMapping(value = "/api/v1/me/bio", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 프로필 글 저장", description = "content(일반 텍스트, maxLength 이하, 빈 글 가능), open(공개). "
            + "글이 그대로면 웹편집기의 꾸밈도 그대로, 바뀌면 일반 텍스트가 됨. 너무 길거나 금지어·제어 문자면 400")
    public AppBioView save(@RequestBody BioForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        bios.saveWords(principal.getUserId(), forms.checked(form));
        return view(principal.getUserId());
    }

    @GetMapping(value = "/api/v1/me/signature", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 서명", description = "내 글 아래에 보이는 서명. 안 썼으면 빈 글. 관리자가 서명을 켜지 않았으면 404(앱은 서명 칸을 숨김)")
    public AppSignatureView mySignature(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireSignatures();
        return signatureView(principal.getUserId());
    }

    @PutMapping(value = "/api/v1/me/signature", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 서명 저장", description = "signature(일반 텍스트, maxLength 이하, 빈 글이면 안 보임). "
            + "너무 길거나 금지어·제어 문자면 400")
    public AppSignatureView saveSignature(@RequestBody SignatureForm form,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        bios.saveSignature(principal.getUserId(), forms.checked(form));
        return signatureView(principal.getUserId());
    }

    @GetMapping(value = "/api/v1/members/{publicId}/profile", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원 프로필 보기", description = "공개 ID(글·댓글의 authorKey)로. nickname, parts([{text, href}], "
            + "href는 링크 주소 또는 null; 비공개·빈 프로필이면 빈 목록), html(웹편집기로 쓴 글을 서버가 만든 HTML, 아니면 null). 없는 회원, 프로필을 쓰지 않으면 404")
    public MemberBioService.BioView profile(@PathVariable String publicId) {
        requireEnabled();
        return bios.byPublicId(publicId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
    }

    private void requireEnabled() {
        if (!bios.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "프로필을 사용하지 않습니다.");
        }
    }

    private void requireSignatures() {
        if (!bios.signaturesEnabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "서명을 사용하지 않습니다.");
        }
    }

    private AppSignatureView signatureView(Long userId) {
        return new AppSignatureView(bios.signatureForm(userId).getSignature(), signatureLimit.maxLength());
    }

    private AppBioView view(Long userId) {
        var form = bios.form(userId);
        return new AppBioView(form.getContent(), form.isOpen(), form.isRich(), limit.maxLength());
    }
}
