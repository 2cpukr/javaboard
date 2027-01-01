package com.javaboard.controller.member;

import com.javaboard.security.social.disconnect.SocialDisconnects;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Where Naver, Kakao and Apple report a person who ended the connection over there; each notice proves itself ({@link SocialDisconnects}). */
@Hidden
@RestController
public class SocialDisconnectController {

    private final SocialDisconnects disconnects;

    public SocialDisconnectController(SocialDisconnects disconnects) {
        this.disconnects = disconnects;
    }

    @PostMapping(SocialDisconnects.PATH + "{provider}")
    public ResponseEntity<Void> report(@PathVariable String provider, HttpServletRequest request) {
        return ResponseEntity.status(disconnects.report(provider, request)).build();
    }
}
