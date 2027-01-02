package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.controller.site.PrefetchRequest;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.collection.CollectionLook;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.ClosedPostException;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionMovedException;
import com.javaboard.service.collection.CollectionReader;
import com.javaboard.service.collection.theme.CollectionPalette;
import com.javaboard.service.collection.visits.CollectionVisits;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.settings.SiteTheme;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * A member's 내 글 모음 as anyone opens it ({@code /moum/<key>}) and a post opened from it, in the collection's own
 * look: no site header or sidebar. What each viewer sees follows the boards' permissions ({@link CollectionReader}).
 */
@SitePage
public class CollectionPageController implements SitePublicPages {

    private final CollectionDirectory collections;
    private final CollectionReader reader;
    private final CollectionPostPage postPage;
    private final BoardAccess access;
    private final CollectionVisits visits;
    private final SiteAddress address;

    public CollectionPageController(CollectionDirectory collections, CollectionReader reader, CollectionPostPage postPage,
                                    BoardAccess access, CollectionVisits visits, SiteAddress address) {
        this.collections = collections;
        this.reader = reader;
        this.postPage = postPage;
        this.access = access;
        this.visits = visits;
        this.address = address;
    }

    @Override
    public List<String> paths() {
        return List.of("/moum/*", "/moum/*/*");
    }

    /** The collection; its member may look at it in an imported theme's colours before saving them ({@code palette}). */
    @GetMapping("/moum/{key}")
    public String collection(@PathVariable String key, @RequestParam(required = false) String palette,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                             HttpServletRequest request, HttpServletResponse response, Model model) {
        if (PrefetchRequest.is(request)) {
            return PrefetchRequest.refuse(response);
        }
        var viewerId = BoardPages.userId(principal);
        var collection = collections.shown(key, viewerId);
        var look = collections.look(collection, viewerId);
        var preview = look.owner()
                ? CollectionPalette.of(palette).map(CollectionPalette::readable) : Optional.<CollectionPalette>empty();
        model.addAttribute("look", preview.map(colors -> look.withPalette(SiteTheme.DEFAULT, colors.code())).orElse(look));
        model.addAttribute("previewed", preview.isPresent());
        model.addAttribute("tiles", reader.tiles(collection, authentication, viewerId));
        addFrame(model, look, authentication);
        visits.page(collection, request, authentication);
        return "collection/page";
    }

    /**
     * A post opened from the collection: only one the viewer sees there; opened like on its board (views, points). A
     * visitor signs in first where its board is for members.
     */
    @GetMapping("/moum/{key}/{articleId:\\d+}")
    public String post(@PathVariable String key, @PathVariable Long articleId,
                       @RequestParam(defaultValue = "1") int cpage,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        if (PrefetchRequest.is(request)) {
            return PrefetchRequest.refuse(response);
        }
        var viewerId = BoardPages.userId(principal);
        var collection = collections.shown(key, viewerId);
        var look = collections.look(collection, viewerId);
        var place = reader.place(collection, articleId, authentication, viewerId);
        if (place.tile().signsIn()) {
            return "redirect:" + place.tile().path();
        }
        Board board = access.open(place.tile().boardCode());
        try {
            postPage.add(model, collection, board, articleId, cpage, principal, authentication, request);
        } catch (ClosedPostException closed) {
            return "redirect:" + BoardPages.postPath(board.getCode(), articleId);
        }
        model.addAttribute("look", look);
        model.addAttribute("place", place);
        addFrame(model, look, authentication);
        visits.post(collection, articleId, request, authentication);
        return "collection/post";
    }

    /** An address the collection had before leads to the same page at its address now. */
    @ExceptionHandler
    public String moved(CollectionMovedException moved, HttpServletRequest request) {
        var rest = request.getRequestURI().substring(request.getContextPath().length()).replaceFirst("^/moum/[^/]+", "");
        return "redirect:/moum/" + moved.key() + rest;
    }

    private void addFrame(Model model, CollectionLook look, Authentication authentication) {
        model.addAttribute("visitor", BoardPages.isVisitor(authentication));
        model.addAttribute("collectionUrl", address.current() + look.path());
        model.addAttribute("pictureUrl", address.current());
    }

    /** An imported theme's colours as a stylesheet (the pages may not carry styles themselves); never anything but colours. */
    @GetMapping("/moum/theme")
    public ResponseEntity<String> theme(@RequestParam("c") String code) {
        var palette = CollectionPalette.of(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/css;charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic()).body(palette.css());
    }
}
