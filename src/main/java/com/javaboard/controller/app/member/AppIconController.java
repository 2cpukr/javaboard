package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppIconView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.member.icon.MemberIconService;
import com.javaboard.service.member.icon.MemberIconSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The member's nickname icon in the app, with the web's rules ({@link MemberIconService}: PNG, JPEG, GIF or WebP, a
 * large one too, redrawn as a PNG at twice the shown size). While administrators have icons off
 * ({@code member.icon_enabled}) every one of them is 404, as on the web.
 */
@RestController
@RequestMapping("/api/v1/me/icon")
@Tag(name = "App - My page", description = "회원 앱: 내 정보, 프로필")
public class AppIconController {

    private final MemberIconService icons;
    private final MemberIconSettings settings;

    public AppIconController(MemberIconService icons, MemberIconSettings settings) {
        this.icons = icons;
        this.settings = settings;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "내 닉네임 아이콘", description = "iconUrl(없으면 null)과 크기 한도. 관리자가 아이콘을 켜지 않았으면 404(앱은 아이콘 칸을 숨김)")
    public AppIconView mine(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        requireEnabled();
        return view(principal.getUserId());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "닉네임 아이콘 올리기", description = "multipart 칸 file(PNG·JPEG·GIF·WebP, maxKb 이하). 서버가 높이의 2배 PNG로 "
            + "다시 그려 바꿈. 그림이 아니거나 크면 400, 관리자가 막은 회원이면 403(detail 문구를 그대로 보여 줌)")
    public AppIconView upload(@RequestParam(value = "file", required = false) MultipartFile file,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        icons.upload(principal.getUserId(), file);
        return view(principal.getUserId());
    }

    @DeleteMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "닉네임 아이콘 지우기", description = "없으면 그대로. 응답 iconUrl은 null")
    public AppIconView remove(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        icons.remove(principal.getUserId());
        return view(principal.getUserId());
    }

    private void requireEnabled() {
        if (!icons.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "닉네임 아이콘을 사용하지 않습니다.");
        }
    }

    private AppIconView view(Long userId) {
        return new AppIconView(icons.url(userId), settings.height(), settings.maxWidth(), (int) (settings.maxBytes() / 1024),
                icons.banned(userId) ? MemberIconService.BANNED : null);
    }
}
