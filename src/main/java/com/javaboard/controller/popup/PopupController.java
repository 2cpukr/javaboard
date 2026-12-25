package com.javaboard.controller.popup;

import com.javaboard.controller.support.PublicImageResponses;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.popup.PopupImageStore;
import com.javaboard.service.popup.SitePopups;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.net.URI;

/**
 * What site visitors reach of popups, open to everyone: the page of a popup opened in its own window, link clicks
 * (counted, then sent to the popup's own stored link, never to an address from the request), the reports of the
 * popup script (shown, "다시 보지 않기") and the popup images.
 */
@Hidden
@Controller
public class PopupController {

    private final SitePopups popups;
    private final PopupImageStore images;

    public PopupController(SitePopups popups, PopupImageStore images) {
        this.popups = popups;
        this.images = images;
    }

    @GetMapping("/popups/{id}")
    public String window(@PathVariable Long id, Model model) {
        model.addAttribute("popup", popups.window(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "팝업을 찾을 수 없습니다.")));
        return "popup/window";
    }

    /** {@code again}: this browser clicked the popup today already, which is not counted. */
    @GetMapping("/popups/{id}/click")
    public ResponseEntity<Void> click(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean again) {
        return popups.click(id, !again)
                .map(link -> ResponseEntity.status(HttpStatus.FOUND).location(URI.create(link))
                        .cacheControl(CacheControl.noStore()).<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/popups/{id}/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seen(@PathVariable Long id) {
        popups.seen(id);
    }

    @PostMapping("/popups/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hidden(@PathVariable Long id) {
        popups.hidden(id);
    }

    @GetMapping(PopupImageStore.URL_PREFIX + "{name}")
    @ResponseBody
    public ResponseEntity<Resource> image(@PathVariable String name) {
        return PublicImageResponses.of(images, name);
    }
}
