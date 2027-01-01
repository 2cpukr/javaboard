package com.javaboard.controller.admin.popup;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.popup.PopupAudience;
import com.javaboard.domain.popup.PopupPlacement;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.popup.PopupEditView;
import com.javaboard.dto.popup.PopupRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.popup.PopupAdminService;
import com.javaboard.service.popup.PopupImageStore;
import com.javaboard.service.popup.SitePopups;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@AdminMenu(value = PopupAdminService.MENU, label = "팝업 관리", group = "팝업", order = 59,
        icon = "M2.25 7.125C2.25 6.504 2.754 6 3.375 6h6c.621 0 1.125.504 1.125 1.125v3.75c0 .621-.504 1.125-1.125 1.125h-6a1.125 1.125 0 0 1-1.125-1.125v-3.75ZM14.25 8.625c0-.621.504-1.125 1.125-1.125h5.25c.621 0 1.125.504 1.125 1.125v8.25c0 .621-.504 1.125-1.125 1.125h-5.25a1.125 1.125 0 0 1-1.125-1.125v-8.25ZM3.75 16.125c0-.621.504-1.125 1.125-1.125h5.25c.621 0 1.125.504 1.125 1.125v2.25c0 .621-.504 1.125-1.125 1.125h-5.25a1.125 1.125 0 0 1-1.125-1.125v-2.25Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class PopupPageController {

    private final PopupAdminService popups;
    private final SitePopups sitePopups;
    private final PopupImageStore images;

    public PopupPageController(PopupAdminService popups, SitePopups sitePopups, PopupImageStore images) {
        this.popups = popups;
        this.sitePopups = sitePopups;
        this.images = images;
    }

    @GetMapping(value = "/admin/popups", produces = MediaType.TEXT_HTML_VALUE)
    public String list(Model model) {
        model.addAttribute("popups", popups.findAll());
        return "admin/popups";
    }

    @GetMapping(value = "/admin/popups/new", produces = MediaType.TEXT_HTML_VALUE)
    public String create(Model model) {
        return form(model, popups.edit(null));
    }

    @GetMapping(value = "/admin/popups/{id}/edit", produces = MediaType.TEXT_HTML_VALUE)
    public String edit(@PathVariable Long id, Model model) {
        return form(model, popups.edit(id));
    }

    /** The form of a new popup like this one (목록의 "복사"). A post, as the images are copied for it; saving comes later. */
    @PostMapping(value = "/admin/popups/{id}/copy", produces = MediaType.TEXT_HTML_VALUE)
    public String copy(@PathVariable Long id, Model model) {
        return form(model, popups.copy(id));
    }

    /** The popup at its size and place on a page that stands in for the site, whatever its period or switch; nothing is counted. */
    @GetMapping(value = "/admin/popups/{id}/preview", produces = MediaType.TEXT_HTML_VALUE)
    public String preview(@PathVariable Long id, Model model) {
        model.addAttribute("popup", sitePopups.preview(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "팝업을 찾을 수 없습니다.")));
        return "popup/draft";
    }

    private String form(Model model, PopupEditView popup) {
        model.addAttribute("popup", popup);
        model.addAttribute("placements", PopupPlacement.values());
        model.addAttribute("audiences", PopupAudience.values());
        model.addAttribute("minSize", PopupRequest.MIN_SIZE);
        model.addAttribute("maxSize", PopupRequest.MAX_SIZE);
        model.addAttribute("maxPosition", PopupRequest.MAX_POSITION);
        model.addAttribute("maxImageBytes", images.maxBytes());
        return "admin/popup-edit";
    }
}
