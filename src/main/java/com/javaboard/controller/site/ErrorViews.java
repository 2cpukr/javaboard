package com.javaboard.controller.site;

import com.javaboard.exception.PageErrors;
import com.javaboard.security.AccountKind;
import com.javaboard.security.admin.AdminAccess;
import com.javaboard.security.admin.AdminEntrances;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

import java.util.HashMap;
import java.util.Map;

/**
 * The page a browser gets for an error (Spring's {@code /error}): what happened in plain words and a way on, instead of
 * the framework's English page. {@code error.html}, or {@code admin/error.html} for a signed-in administrator in the
 * admin area; anybody else gets the site's page there too, so it does not show that there is an admin area.
 */
@Component
class ErrorViews implements ErrorViewResolver {

    private record Words(String message, String help) {
    }

    private static final Words TRY_AGAIN = new Words("요청을 처리하지 못했습니다", "화면을 새로 고친 뒤 다시 해 주세요.");

    private final AdminEntrances entrances;
    private final AdminAccess access;

    ErrorViews(AdminEntrances entrances, AdminAccess access) {
        this.access = access;
        this.entrances = entrances;
    }

    @Override
    public ModelAndView resolveErrorView(HttpServletRequest request, HttpStatus status, Map<String, Object> model) {
        boolean admin = AccountKind.ADMINISTRATOR.matches(SecurityContextHolder.getContext().getAuthentication())
                && entrances.failedInAdminArea(request, access);
        var words = PageErrors.said(request).map(said -> new Words(said, PageErrors.help(request))).orElseGet(() -> words(request, status, admin));
        var shown = new HashMap<String, Object>();
        shown.put("errorCode", status.value());
        shown.put("errorMessage", words.message());
        shown.put("errorHelp", words.help());
        return new ModelAndView(admin ? "admin/error" : "error", shown, status);
    }

    private static Words words(HttpServletRequest request, HttpStatus status, boolean admin) {
        if (status.is5xxServerError()) {
            return new Words("화면을 여는 중에 문제가 생겼습니다", "잠시 뒤 다시 해 주세요.");
        }
        return switch (status) {
            case NOT_FOUND -> new Words("찾는 화면이 없습니다", "주소가 바뀌었거나 없어진 화면입니다.");
            // A refused form is mostly one whose page is out of date, not a missing right.
            case FORBIDDEN -> !"GET".equals(request.getAttribute(RequestDispatcher.ERROR_METHOD)) ? TRY_AGAIN
                    : new Words("권한이 없습니다", admin ? "최고 관리자에게 메뉴 권한을 부탁하세요."
                            : "이 화면을 볼 수 있는 계정이 아닙니다.");
            default -> TRY_AGAIN;
        };
    }
}
