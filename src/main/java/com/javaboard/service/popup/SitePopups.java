package com.javaboard.service.popup;

import com.javaboard.domain.popup.Popup;
import com.javaboard.domain.popup.PopupAudience;
import com.javaboard.domain.popup.PopupPlacement;
import com.javaboard.dto.popup.PopupRequest;
import com.javaboard.dto.popup.ShownPopup;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.common.KeptValue;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The popups site pages open ({@code @sitePopups} in {@code fragments/popup}). The active popups are read and drawn
 * once and kept for {@code javaboard.popup.cache-ttl} (dropped at once when an administrator changes popups,
 * {@link PopupsChangedEvent}); each page then picks those inside their period for its place (home or any page) and
 * the visitor (signed in or not). The browser decides what to open ("다시 보지 않기" is kept there) and reports what it
 * showed ({@link #seen}) and hid ({@link #hidden}); link clicks come through {@link #click}. Robots are not counted.
 */
@Service("sitePopups")
public class SitePopups {

    private record Entry(PopupPlacement placement, PopupAudience audience, Instant startsAt, Instant endsAt,
                         String link, ShownPopup shown) {

        boolean showingAt(Instant now) {
            return (startsAt == null || !now.isBefore(startsAt)) && (endsAt == null || now.isBefore(endsAt));
        }
    }

    private final PopupRepository popups;
    private final PopupImageService images;
    private final PopupBody body;
    private final PopupCounter counter;
    private final KeptValue<List<Entry>> kept;

    public SitePopups(PopupRepository popups, PopupImageService images, PopupBody body, PopupCounter counter,
                      @Value("${javaboard.popup.cache-ttl:30s}") Duration ttl) {
        this.popups = popups;
        this.images = images;
        this.body = body;
        this.counter = counter;
        this.kept = new KeptValue<>(ttl);
    }

    /** The popups this page may open: every page's, plus the home page's on {@code /}, for this visitor, now. */
    @Transactional(readOnly = true)
    public List<ShownPopup> show() {
        var request = currentRequest();
        return show(request.map(r -> (r.getContextPath() + "/").equals(r.getRequestURI())).orElse(false));
    }

    /** The popups a screen may open for this visitor, now: every page's, plus the home page's when {@code home}. */
    @Transactional(readOnly = true)
    public List<ShownPopup> show(boolean home) {
        boolean signedIn = signedIn();
        var now = Instant.now();
        return live().stream()
                .filter(entry -> entry.showingAt(now) && entry.placement().shows(home) && entry.audience().shows(signedIn))
                .map(Entry::shown).toList();
    }

    /** A popup opened in its own window: while it is shown to this visitor. */
    @Transactional(readOnly = true)
    public Optional<ShownPopup> window(Long id) {
        var now = Instant.now();
        boolean signedIn = signedIn();
        return find(id).filter(entry -> entry.showingAt(now) && entry.audience().shows(signedIn)).map(Entry::shown);
    }

    /** Any popup as it would open, whatever its period or switch, for administrators' preview. */
    @Transactional(readOnly = true)
    public Optional<ShownPopup> preview(Long id) {
        return popups.findById(id).map(popup -> toShown(popup,
                body.html(popup, images.shown(List.of(id)).getOrDefault(id, Map.of()))));
    }

    /**
     * A popup as it would open if it were saved as {@code request} ({@code id} null: a new one), for the form's
     * preview: checked and drawn like a saved one, but nothing is kept. Its link is not followed there.
     */
    @Transactional(readOnly = true)
    public ShownPopup draft(Long id, PopupRequest request) {
        var checked = body.check(request);
        var popup = new Popup(request.name());
        popup.place(request.name(), request.type(), request.placement(), request.audience(), null, null, true);
        popup.frame(request.width(), request.height(), request.positionTop(), request.offsetX(),
                request.backgroundImage(), request.imageFill());
        popup.write(checked.format(), checked.text(), checked.doc());
        popup.behave(null, false, request.hideDays());
        return toShown(popup, "draft", body.html(popup, images.shownInDraft(id, checked.images())));
    }

    /** The browser with this day's {@code mark} (service/visitor/DailyMark) showed the popup: counted once a day. */
    @Transactional(readOnly = true)
    public void seen(Long id, String mark) {
        if (countable(id)) {
            counter.impression(id, mark);
        }
    }

    /** The visitor chose "다시 보지 않기": counted once a day for that browser's {@code mark}. */
    @Transactional(readOnly = true)
    public void hidden(Long id, String mark) {
        if (countable(id)) {
            counter.hide(id, mark);
        }
    }

    /** A link written into the popup's body was followed: counted once a day for that browser's {@code mark}, as {@link #click}. */
    @Transactional(readOnly = true)
    public void clicked(Long id, String mark) {
        if (countable(id)) {
            counter.click(id, mark);
        }
    }

    /**
     * Where a click on the popup goes: its link while it is shown (counted once a day for {@code mark}, not at
     * all when that is {@code null}), or still its link when a page opened earlier is clicked after it ended; empty when it has no link.
     */
    @Transactional(readOnly = true)
    public Optional<String> click(Long id, String mark) {
        if (mark != null && countable(id)) {
            counter.click(id, mark);
        }
        return find(id).map(Entry::link).or(() -> popups.findById(id).map(Popup::getLinkUrl));
    }

    @TransactionalEventListener
    public void onChanged(PopupsChangedEvent event) {
        kept.clear();
    }

    private boolean countable(Long id) {
        var now = Instant.now();
        return find(id).filter(entry -> entry.showingAt(now)).isPresent();
    }

    private Optional<Entry> find(Long id) {
        return live().stream().filter(entry -> entry.shown().id().equals(id)).findFirst();
    }

    private List<Entry> live() {
        return kept.get(this::read);
    }

    private List<Entry> read() {
        var loaded = popups.findLive();
        var shownImages = images.shown(loaded.stream().map(Popup::getId).toList());
        return loaded.stream().map(popup -> new Entry(popup.getPlacement(), popup.getAudience(),
                popup.getStartsAt(), popup.getEndsAt(), popup.getLinkUrl(),
                toShown(popup, body.html(popup, shownImages.getOrDefault(popup.getId(), Map.of()))))).toList();
    }

    private static ShownPopup toShown(Popup popup, String html) {
        return toShown(popup, String.valueOf(popup.getId()), html);
    }

    private static ShownPopup toShown(Popup popup, String key, String html) {
        return new ShownPopup(popup.getId(), key, popup.getName(),
                popup.getType().name(), popup.getWidth(), popup.getHeight(), popup.getPositionTop(),
                popup.getOffsetX(), PopupImageStore.url(popup.getBackgroundImage()), popup.isImageFill(), html != null, html,
                popup.getContent(), popup.getLinkUrl() == null ? null : "/popups/" + popup.getId() + "/click",
                popup.isOpenInNewWindow(), popup.getHideDays(), ShownPopup.hideLabel(popup.getHideDays()));
    }

    private static boolean signedIn() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal;
    }

    private static Optional<HttpServletRequest> currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? Optional.of(attributes.getRequest()) : Optional.empty();
    }
}
