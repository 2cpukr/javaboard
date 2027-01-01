package com.javaboard.controller.popup;

import com.javaboard.controller.visitor.MarkedVisits;
import com.javaboard.controller.support.PublicImageResponses;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.popup.PopupImageStore;
import com.javaboard.service.popup.SitePopups;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;


/**
 * What site visitors reach of popups, open to everyone: the page of a popup opened in its own window, link clicks
 * (counted, then sent to the popup's own stored link, never to an address from the request), the reports of the
 * popup script (shown, a link of its body followed, "다시 보지 않기"), each counted once a day per browser ({@link MarkedVisits}), and the popup images.
 */
@Hidden
@Controller
public class PopupController {

    private final SitePopups popups;
    private final PopupImageStore images;
    private final MarkedVisits visits;

    public PopupController(SitePopups popups, PopupImageStore images, MarkedVisits visits) {
        this.visits = visits;
        this.popups = popups;
        this.images = images;
    }

    @GetMapping("/popups/{id}")
    public String window(@PathVariable Long id, Model model) {
        model.addAttribute("popup", popups.window(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "팝업을 찾을 수 없습니다.")));
        return "popup/window";
    }

    @GetMapping("/popups/{id}/click")
    public ResponseEntity<Void> click(@PathVariable Long id, HttpServletRequest request, HttpServletResponse response) {
        return visits.click(request, response, "/popups/" + id + "/click", mark -> popups.click(id, mark));
    }

    @PostMapping("/popups/{id}/seen")
    public ResponseEntity<Void> seen(@PathVariable Long id, HttpServletRequest request, HttpServletResponse response) {
        return visits.report(request, response, mark -> popups.seen(id, mark));
    }

    /** A link written into the popup's body was followed, straight to its address; the popup's own link: {@link #click}. */
    @PostMapping("/popups/{id}/clicked")
    public ResponseEntity<Void> clicked(@PathVariable Long id, HttpServletRequest request, HttpServletResponse response) {
        return visits.report(request, response, mark -> popups.clicked(id, mark));
    }

    @PostMapping("/popups/{id}/hidden")
    public ResponseEntity<Void> hidden(@PathVariable Long id, HttpServletRequest request, HttpServletResponse response) {
        return visits.report(request, response, mark -> popups.hidden(id, mark));
    }

    @GetMapping(PopupImageStore.URL_PREFIX + "{name}")
    @ResponseBody
    public ResponseEntity<Resource> image(@PathVariable String name) {
        return PublicImageResponses.of(images, name);
    }
}
