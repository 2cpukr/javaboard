package com.javaboard.controller.minigame;

import com.javaboard.controller.board.AttachmentController;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.minigame.vote.DailyVotePhotoDesk;
import com.javaboard.service.minigame.vote.DailyVotePhotos;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** The daily votes' photos: shown to everyone, put up and taken down by administrators ({@link DailyVoteAdministrators}). */
@SitePage
public class DailyVotePhotoController implements SitePublicPages {

    private final DailyVotePhotos photos;
    private final DailyVotePhotoDesk desk;
    private final ThumbnailQueue thumbnails;
    private final DailyVoteAdministrators administrators;

    public DailyVotePhotoController(DailyVotePhotos photos, DailyVotePhotoDesk desk, ThumbnailQueue thumbnails,
                                    DailyVoteAdministrators administrators) {
        this.photos = photos;
        this.desk = desk;
        this.thumbnails = thumbnails;
        this.administrators = administrators;
    }

    @Override
    public List<String> paths() {
        return List.of("/games/vote/photos/*");
    }

    @GetMapping("/games/vote/photos/{id}")
    public ResponseEntity<Resource> photo(@PathVariable Long id, @RequestParam(required = false) String size) {
        thumbnails.await(DailyVotePhotos.THUMBNAILS, id);
        return FileResponses.shown(photos.send(id, AttachmentController.SMALL.equals(size)));
    }

    /** On a candidate, or else on the vote of now. */
    @PostMapping("/games/vote/photos")
    public String put(@RequestParam(required = false) Long candidate, @RequestParam(required = false) Long vote,
                      @RequestParam MultipartFile files, @RequestParam(defaultValue = "1") int page, Authentication authentication,
                      @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes redirect) {
        requireAdministrator(authentication);
        return DailyVoteController.act(page, redirect, () -> {
            if (candidate != null) {
                desk.putOnCandidate(principal.getUserId(), candidate, files);
            } else {
                desk.putOnVote(principal.getUserId(), vote, files);
            }
            return "사진을 넣었습니다.";
        });
    }

    @PostMapping("/games/vote/photos/{id}/remove")
    public String remove(@PathVariable Long id, @RequestParam(defaultValue = "1") int page, Authentication authentication,
                         RedirectAttributes redirect) {
        requireAdministrator(authentication);
        return DailyVoteController.act(page, redirect, () -> {
            desk.remove(id);
            return "사진을 내렸습니다.";
        });
    }

    private void requireAdministrator(Authentication authentication) {
        if (!administrators.are(authentication)) {
            throw new AccessDeniedException("Only administrators change photos of the daily vote");
        }
    }
}
