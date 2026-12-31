package com.javaboard.controller.attendance;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.attendance.AttendanceForm;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.attendance.AttendanceAdminService;
import com.javaboard.service.attendance.AttendanceQueryService;
import com.javaboard.service.attendance.AttendanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * The attendance page ({@code templates/attendance.html}): everyone sees the calendar, a day's attendance in arrival
 * order (a calendar day picks the day) and the week's ranking (hall of fame); members attend once a day with a greeting and may delete their own greetings (losing their points).
 * Administrators who manage the attendance menu delete anyone's here; the member keeps the points.
 */
@SitePage
public class AttendanceController implements SitePublicPages {

    private final AttendanceQueryService query;
    private final AttendanceService attendance;
    private final AdminMenuAccess menus;

    public AttendanceController(AttendanceQueryService query, AttendanceService attendance, AdminMenuAccess menus) {
        this.query = query;
        this.attendance = attendance;
        this.menus = menus;
    }

    @GetMapping("/attendance")
    public String page(@RequestParam(required = false) String month, @RequestParam(required = false) String date,
                       @RequestParam(defaultValue = "1") int page,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        if (!query.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new AttendanceForm());
        }
        var view = query.page(principal == null ? null : principal.getUserId(), month, date, page);
        model.addAttribute("attendance", view);
        model.addAttribute("removes", menus.canManage(AttendanceAdminService.MENU));
        model.addAttribute("nav", PageNavigation.of(view.greetings().getNumber() + 1, view.greetings().getTotalPages()));
        return "attendance";
    }

    @PostMapping("/attendance")
    public String attend(@Valid @ModelAttribute("form") AttendanceForm form, BindingResult result,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request, Model model) {
        if (!result.hasErrors()) {
            try {
                attendance.attend(principal.getUserId(), form.getGreeting(), form.getChoice(), request.getRemoteAddr());
                return "redirect:/attendance?attended";
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND || e.getStatus() == HttpStatus.FORBIDDEN) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return page(null, null, 1, principal, model);
    }

    @PostMapping("/attendance/{id}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        attendance.deleteOwn(principal.getUserId(), id);
        return "redirect:/attendance?deleted";
    }

    /** An administrator deletes someone's greeting and stays on the list's page. */
    @PostMapping("/attendance/{id}/remove")
    public String remove(@PathVariable Long id, @RequestParam(defaultValue = "1") int page) {
        menus.require(AttendanceAdminService.MENU, AclPermission.MANAGE);
        return "redirect:/attendance?removed&date=" + attendance.deleteByAdministrator(id) + "&page=" + page;
    }

    /** The attendance page: everyone sees it, members check in. */
    @Override
    public List<String> paths() {
        return List.of("/attendance");
    }
}
