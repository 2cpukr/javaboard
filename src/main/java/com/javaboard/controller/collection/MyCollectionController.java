package com.javaboard.controller.collection;

import com.javaboard.controller.member.MyInfoLine;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.dto.collection.CollectionPostSearch;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.CollectionAddresses;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionEditor;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionSwitch;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

/**
 * 마이페이지 "내 글 모음": the member opens or closes their collection, gives it an address, picks its posts and orders them; how
 * it looks is changed by {@link MyCollectionLookController}. Every change goes back to its tab with {@code saved} or
 * {@code problem}. 404 while the site has collections off.
 */
@SitePage
@RequestMapping(MyCollectionPage.PATH)
public class MyCollectionController {

    private static final String PAGE = "redirect:" + MyCollectionPage.PATH;

    private final MyCollectionPage page;
    private final CollectionEditor editor;
    private final CollectionItems items;
    private final CollectionAddresses addresses;
    private final BoardAccess access;

    public MyCollectionController(MyCollectionPage page, CollectionEditor editor, CollectionItems items,
                                  CollectionAddresses addresses, BoardAccess access) {
        this.page = page;
        this.editor = editor;
        this.items = items;
        this.addresses = addresses;
        this.access = access;
    }

    /** {@code address}: "edit" opens the box of the address, as its link does without scripts. */
    @GetMapping
    public String show(@RequestParam(defaultValue = "") String address, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       Model model) {
        model.addAttribute("addressOpen", "edit".equals(address));
        return page.posts(principal.getUserId(), model);
    }

    /** The member's own posts to put in. */
    @GetMapping("/add")
    public String find(@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        return this.page.find(principal.getUserId(), new CollectionPostSearch(q), page, authentication, model);
    }

    @PostMapping("/open")
    public String open(@RequestParam boolean open, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       RedirectAttributes flash) {
        editor.open(principal.getUserId(), open);
        return saved(flash, open ? "모음을 열었습니다." : "모음을 닫았습니다.");
    }

    /** Gives the collection an address; the last change allowed is asked about first. */
    @PostMapping("/address")
    public String address(@RequestParam(defaultValue = "") String address, @RequestParam(defaultValue = "false") boolean confirmed,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        try {
            if (addresses.change(principal.getUserId(), address, confirmed) == CollectionAddresses.Result.SAVED) {
                return saved(flash, "모음 주소를 저장했습니다.");
            }
            flash.addFlashAttribute("addressLast", CollectionAddresses.written(address));
        } catch (BusinessException e) {
            flash.addFlashAttribute("addressProblem", e.getMessage());
        }
        flash.addFlashAttribute("addressTyped", address);
        return PAGE;
    }

    /** Puts a post in ({@code board}: its board's code) and goes back to the same place of the same search. */
    @PostMapping("/add")
    public String add(@RequestParam String board, @RequestParam Long id, @RequestParam(required = false) String q,
                      @RequestParam(defaultValue = "1") int page, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                      RedirectAttributes flash) {
        try {
            var scope = items.add(principal.getUserId(), access.open(board), id);
            // Who reads it is on the list already, unless it is not everyone.
            flash.addFlashAttribute("saved", "모음에 넣었습니다."
                    + (scope.kind() == CollectionScope.Kind.EVERYONE ? "" : " " + scope.label() + scope.rest()));
        } catch (BusinessException e) {
            flash.addFlashAttribute("problem", e.getMessage());
        }
        return PAGE + "/add" + new CollectionPostSearch(q).link(page) + "#post-" + id;
    }

    @PostMapping("/posts/{articleId}/move")
    public String move(@PathVariable Long articleId, @RequestParam CollectionMove.To to, @RequestParam(required = false) Long before,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        items.move(principal.getUserId(), articleId, new CollectionMove(to, before));
        return PAGE + "#post-" + articleId;
    }

    /** The same for a row dragged to its place, which is there already (site-ui/sort-rows.js). */
    @PostMapping(value = "/posts/{articleId}/move", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> moveInPlace(@PathVariable Long articleId, @RequestParam CollectionMove.To to,
                                            @RequestParam(required = false) Long before,
                                            @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        items.move(principal.getUserId(), articleId, new CollectionMove(to, before));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/posts/{articleId}/delete")
    public String remove(@PathVariable Long articleId, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         RedirectAttributes flash) {
        items.remove(principal.getUserId(), articleId);
        return saved(flash, "모음에서 뺐습니다. 원래 글은 그대로 있습니다.");
    }

    private static String saved(RedirectAttributes flash, String message) {
        flash.addFlashAttribute("saved", message);
        return PAGE;
    }

    /** Whether it is open now, on 내 정보, while the site has collections. */
    @Component
    @Order(50)
    static class Line implements MyInfoLine {

        private final CollectionSwitch collectionSwitch;
        private final CollectionDirectory collections;

        Line(CollectionSwitch collectionSwitch, CollectionDirectory collections) {
            this.collectionSwitch = collectionSwitch;
            this.collections = collections;
        }

        @Override
        public boolean profile() {
            return true;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            if (!collectionSwitch.enabled()) {
                return Optional.empty();
            }
            boolean open = collections.own(userId).filter(PostCollection::isOpen).isPresent();
            return Optional.of(new MyInfoLine.Line("my-collection-link", "내 글 모음", open ? "열림" : "닫힘", MyCollectionPage.PATH));
        }
    }
}
