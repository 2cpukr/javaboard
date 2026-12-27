package com.javaboard.controller.app.point;

import com.javaboard.dto.app.AppPointPolicyView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.policy.PointPolicyPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The point policy in the member app: the web page's parts ({@link PointPolicyPage}) as JSON, open to everyone while
 * the point system is on (404 while it is off). Board rows are the boards the viewer may see, as on the web.
 */
@RestController
@Tag(name = "App - Points", description = "회원 앱: 포인트 정책")
public class AppPointPolicyController {

    public static final String PATH = "/api/v1/points/policy";

    private final PointPolicyPage page;

    public AppPointPolicyController(PointPolicyPage page) {
        this.page = page;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "포인트 정책", description = "로그인·쪽지·만료, 볼 수 있는 게시판의 포인트, 출석체크 등 지금 설정으로 만든 절. "
            + "누구나, 포인트를 쓰지 않으면 404")
    public AppPointPolicyView policy(Authentication authentication) {
        return new AppPointPolicyView(PointPolicyPage.TITLE, page.view(authentication)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "포인트 기능을 쓰지 않습니다.")));
    }
}
