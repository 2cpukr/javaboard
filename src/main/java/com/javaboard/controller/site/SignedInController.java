package com.javaboard.controller.site;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Whether the browser is still signed in: 200, or 401 (SecurityConfig: every address not opened to visitors). Asking
 * counts as using the session, which is what the post form asks it for while a long text is typed
 * ({@code site-ui/stay-signed-in.js}). Not a page: no visitor counts, nothing recorded.
 */
@Hidden
@RestController
public class SignedInController {

    public static final String PATH = "/signed-in";

    /** @param signedIn always true: a visitor is refused before */
    public record SignedIn(boolean signedIn) {
    }

    @GetMapping(PATH)
    public SignedIn signedIn() {
        return new SignedIn(true);
    }
}
