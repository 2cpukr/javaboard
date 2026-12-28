package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.service.board.WritePlaces;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Where to write ({@code /write}, the pen over a phone's lists of every board, fragments/phone-top): the boards the member
 * may write on ({@link WritePlaces}), each a link to its form. For who is signed in.
 */
@SitePage
public class WritePlaceController {

    private final WritePlaces places;

    public WritePlaceController(WritePlaces places) {
        this.places = places;
    }

    @GetMapping(value = "/write", produces = MediaType.TEXT_HTML_VALUE)
    public String places(Authentication authentication, Model model) {
        model.addAttribute("places", places.of(authentication));
        return "board/write-place";
    }
}
