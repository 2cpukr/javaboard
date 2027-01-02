package com.javaboard.service.popup;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.domain.popup.Popup;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.popup.PopupAdminView;
import com.javaboard.dto.popup.PopupEditView;
import com.javaboard.dto.popup.PopupRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.popup.PopupDailyStatRepository;
import com.javaboard.repository.popup.PopupRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.LinkUrls;
import com.javaboard.service.common.ShowingPeriod;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Popup notices ({@code popups}) on the admin menu {@value #MENU}. The period is entered in the service time zone; a
 * background image must be one uploaded to {@link PopupImageStore}; the body is checked by {@link PopupBody}. Deleting
 * a popup deletes its images and statistics with it, and is refused while it is shown on the site (사용자 결정 2027-01-02).
 * Every change is audited in the same transaction and refreshes the popups of the site pages.
 */
@Service
public class PopupAdminService {

    public static final String MENU = "popups";
    private static final String COPIED = " (복사)";

    private final PopupRepository popups;
    private final PopupDailyStatRepository stats;
    private final PopupImageStore store;
    private final PopupImageService images;
    private final PopupBody body;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;

    public PopupAdminService(PopupRepository popups, PopupDailyStatRepository stats, PopupImageStore store,
                             PopupImageService images, PopupBody body, AuditRecorder auditRecorder,
                             DisplayTime displayTime, ApplicationEventPublisher events) {
        this.popups = popups;
        this.stats = stats;
        this.store = store;
        this.images = images;
        this.body = body;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
    }

    /** Every popup in display order. */
    @Transactional(readOnly = true)
    public List<PopupAdminView> findAll() {
        var now = Instant.now();
        return popups.findAllInOrder().stream().map(popup -> toView(popup, now)).toList();
    }

    /** The form of a popup, or of a new one ({@code id} null). */
    @Transactional(readOnly = true)
    public PopupEditView edit(Long id) {
        var popup = id == null ? null : find(id);
        if (popup == null) {
            return new PopupEditView(null, "", "LAYER", "HOME", "ALL", "", "", 400, 400, null, null, null, null, false,
                    "TEXT", "", body.editor(null), "", false, 1, true);
        }
        return form(popup, popup.getId(), popup.getName(), displayTime.toInput(popup.getStartsAt()),
                displayTime.toInput(popup.getEndsAt()), popup.getBackgroundImage(), body.editor(popup), popup.isActive());
    }

    /**
     * The form of a new popup like this one, to announce the same again to those who hid it: everything but its days,
     * with images of its own, and switched on. Nothing is saved yet; images of a form left unsaved are cleared within a day or so.
     */
    @Transactional
    public PopupEditView copy(Long id) {
        var popup = find(id);
        var editor = body.editor(popup, images.copies(id));
        String name = popup.getName().substring(0, Math.min(popup.getName().length(), PopupRequest.MAX_NAME - COPIED.length()));
        return form(popup, null, name + COPIED, "", "", store.copy(popup.getBackgroundImage()), editor, true);
    }

    private static PopupEditView form(Popup popup, Long id, String name, String startsAt, String endsAt, String background,
                                      EditorFormView editor, boolean active) {
        return new PopupEditView(id, name, popup.getType().name(), popup.getPlacement().name(),
                popup.getAudience().name(), startsAt, endsAt, popup.getWidth(), popup.getHeight(), popup.getPositionTop(),
                popup.getOffsetX(), background, PopupImageStore.url(background),
                popup.isImageFill(), popup.getContentFormat().name(), popup.getContent(), editor,
                Objects.toString(popup.getLinkUrl(), ""), popup.isOpenInNewWindow(), popup.getHideDays(), active);
    }

    /** Saves a new popup first in the list, so it shows on top. */
    @Transactional
    public PopupAdminView create(PopupRequest request) {
        var popup = new Popup(request.name());
        var shown = apply(popup, request);
        popups.moveAllDown();
        popup = popups.saveAndFlush(popup);
        images.keepOnly(popup.getId(), shown.images());
        auditRecorder.recordAdminAction(AuditAction.POPUP_CREATE, String.valueOf(popup.getId()), "type=" + popup.getType());
        events.publishEvent(new PopupsChangedEvent());
        return toView(popup, Instant.now());
    }

    @Transactional
    public PopupAdminView update(Long id, PopupRequest request) {
        var popup = find(id);
        String previousBackground = popup.getBackgroundImage();
        var shown = apply(popup, request);
        if (previousBackground != null && !previousBackground.equals(popup.getBackgroundImage())) {
            store.deleteAfterCommit(previousBackground);
        }
        images.keepOnly(id, shown.images());
        auditRecorder.recordAdminAction(AuditAction.POPUP_UPDATE, String.valueOf(id), "type=" + popup.getType());
        events.publishEvent(new PopupsChangedEvent());
        return toView(popup, Instant.now());
    }

    /** Switches a popup on or off (the list's switch); nothing happens when it is so already. */
    @Transactional
    public void turn(Long id, boolean on) {
        if (find(id).turn(on)) {
            auditRecorder.recordAdminAction(AuditAction.POPUP_UPDATE, String.valueOf(id), "active=" + on);
            events.publishEvent(new PopupsChangedEvent());
        }
    }

    /** Moves a popup one place up or down in the list (▲▼); nothing happens when it is already at that end. */
    @Transactional
    public void move(Long id, MoveDirection direction) {
        if (direction.move(popups.findAllInOrder(), find(id), Popup::moveTo)) {
            auditRecorder.recordAdminAction(AuditAction.POPUP_PLACE, String.valueOf(id));
            events.publishEvent(new PopupsChangedEvent());
        }
    }

    /** Refused while the popup is shown; counts still in memory are dropped when they find no popup ({@link PopupStatsWriter}). */
    @Transactional
    public void delete(Long id) {
        var popup = find(id);
        if (status(popup, Instant.now()) == ShowingStatus.LIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "게시 중인 팝업은 삭제할 수 없습니다. 먼저 스위치를 끄세요.");
        }
        stats.deleteOf(id);
        images.deleteAll(id);
        popups.delete(popup);
        store.deleteAfterCommit(popup.getBackgroundImage());
        auditRecorder.recordAdminAction(AuditAction.POPUP_DELETE, String.valueOf(id));
        events.publishEvent(new PopupsChangedEvent());
    }

    private Popup find(Long id) {
        return popups.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "팝업을 찾을 수 없습니다."));
    }

    private PopupBody.Checked apply(Popup popup, PopupRequest request) {
        var period = new ShowingPeriod(displayTime.toInstant(request.startsAt()), displayTime.toInstant(request.endsAt()));
        if (request.backgroundImage() != null && !store.exists(request.backgroundImage())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "backgroundImage", "그림을 다시 올려 주세요.");
        }
        var checked = body.check(request);
        if (request.backgroundImage() == null && checked.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "backgroundImage", "그림을 올리거나 글을 적어 주세요.");
        }
        popup.place(request.name(), request.type(), request.placement(), request.audience(), period.startsAt(), period.endsAt(),
                request.active());
        popup.frame(request.width(), request.height(), request.positionTop(), request.offsetX(),
                request.backgroundImage(), request.imageFill());
        popup.write(checked.format(), checked.text(), checked.doc());
        popup.behave(LinkUrls.checked(request.linkUrl()), request.openInNewWindow(), request.hideDays());
        return checked;
    }

    private PopupAdminView toView(Popup popup, Instant now) {
        return new PopupAdminView(popup.getId(), popup.getName(), popup.getType().name(), popup.getType().label(),
                popup.getPlacement().label(), popup.getAudience().label(), popup.getWidth(), popup.getHeight(),
                popup.getPositionTop(), popup.getOffsetX(), popup.getContentFormat().label(), popup.getHideDays(),
                displayTime.periodStart(popup.getStartsAt()), displayTime.periodEnd(popup.getEndsAt()),
                popup.isActive(),
                status(popup, now).name());
    }

    private static ShowingStatus status(Popup popup, Instant now) {
        return ShowingStatus.of(popup.isActive(), popup.getStartsAt(), popup.getEndsAt(), now);
    }
}
