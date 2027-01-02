package com.javaboard.service.decoration;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.ImageType;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.domain.common.ShownForPeriod;
import com.javaboard.domain.decoration.SiteDecoration;
import com.javaboard.dto.decoration.SiteDecorationAdminView;
import com.javaboard.dto.decoration.SiteDecorationAdminView.Picture;
import com.javaboard.dto.decoration.SiteDecorationImageView;
import com.javaboard.dto.decoration.SiteDecorationRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.decoration.SiteDecorationRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.ShowingPeriod;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * The holiday pictures ({@code site_decorations}) hung on every site page for a period ({@link SiteDecorations}), on the
 * admin menu {@value #MENU}. A picture is redrawn as a PNG no larger than its place needs. Copied decorations share pictures,
 * so none is deleted here ({@link DecorationPicturesInUse}). Every change is audited in the same transaction and shows on
 * the site at once.
 */
@Service
public class SiteDecorationAdminService {

    public static final String MENU = "site-decorations";

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);
    private static final String COVERED = "다른 장식에 가려짐";

    private final SiteDecorationRepository decorations;
    private final SiteIconStore pictures;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;

    public SiteDecorationAdminService(SiteDecorationRepository decorations, SiteIconStore pictures, AuditRecorder auditRecorder,
                                      DisplayTime displayTime, ApplicationEventPublisher events) {
        this.decorations = decorations;
        this.pictures = pictures;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<SiteDecorationAdminView> findAll() {
        var now = Instant.now();
        var all = decorations.findAll();
        var shown = ShownForPeriod.shown(all, now).orElse(null);
        return ShownForPeriod.listed(all, now).stream().map(one -> toView(one, now, shown)).toList();
    }

    /** Keeps an uploaded picture redrawn for its place; a small one is not enlarged. */
    public SiteDecorationImageView upload(DecorationPlace place, MultipartFile file) {
        var picture = UploadedPicture.read(file, "장식", MAX_BYTES, ACCEPTED, place.width, place.height);
        var drawn = UploadedPicture.fit(picture, Math.min(place.width, picture.getWidth()),
                Math.min(place.height, picture.getHeight()), 0, 0);
        String name = pictures.store(UploadedPicture.png(drawn), ImageType.PNG);
        return new SiteDecorationImageView(name, pictures.urlOf(name));
    }

    @Transactional
    public SiteDecorationAdminView create(SiteDecorationRequest request) {
        var decoration = new SiteDecoration();
        apply(decoration, request);
        decoration = decorations.saveAndFlush(decoration);
        changed(AuditAction.SITE_DECORATION_CREATE, decoration.getId(), null);
        return toView(decoration, Instant.now(), decoration);
    }

    @Transactional
    public SiteDecorationAdminView update(Long id, SiteDecorationRequest request) {
        var decoration = find(id);
        apply(decoration, request);
        changed(AuditAction.SITE_DECORATION_UPDATE, id, null);
        return toView(decoration, Instant.now(), decoration);
    }

    /** Switches one on or off (the list's switch); nothing happens when it is so already. */
    @Transactional
    public void turn(Long id, boolean on) {
        if (find(id).turn(on)) {
            changed(AuditAction.SITE_DECORATION_UPDATE, id, "active=" + on);
        }
    }

    @Transactional
    public void delete(Long id) {
        decorations.delete(find(id));
        changed(AuditAction.SITE_DECORATION_DELETE, id, null);
    }

    private SiteDecoration find(Long id) {
        return decorations.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "장식을 찾을 수 없습니다."));
    }

    private void apply(SiteDecoration decoration, SiteDecorationRequest request) {
        var period = new ShowingPeriod(displayTime.toInstant(request.startsAt()), displayTime.toInstant(request.endsAt()));
        if (request.topImage() == null && request.topPhoneImage() != null) {
            throw invalid("topImage", "휴대폰 그림만 걸 수는 없습니다. PC 그림도 올려 주세요.");
        }
        if (request.topImage() == null && request.leftImage() == null && request.rightImage() == null) {
            throw invalid("topImage", "맨 위나 본문 양옆 가운데 한 곳은 그림을 올려 주세요.");
        }
        requirePicture("topImage", request.topImage());
        requirePicture("topPhoneImage", request.topPhoneImage());
        requirePicture("leftImage", request.leftImage());
        requirePicture("rightImage", request.rightImage());
        decoration.show(request.name(), period.startsAt(), period.endsAt(), request.active());
        decoration.hang(request.topImage(), request.topPhoneImage(), request.leftImage(), request.rightImage());
        decoration.place(request.leftDown(), request.leftAcross(), request.rightDown(), request.rightAcross());
    }

    private void requirePicture(String field, String image) {
        if (image != null && !pictures.exists(image)) {
            throw invalid(field, SiteDecorationRequest.PICTURE_AGAIN);
        }
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, field, message);
    }

    private void changed(AuditAction action, Long id, String detail) {
        auditRecorder.recordAdminAction(action, String.valueOf(id), detail);
        events.publishEvent(new SiteDecorationsChangedEvent());
    }

    private SiteDecorationAdminView toView(SiteDecoration one, Instant now, SiteDecoration shown) {
        var status = one.statusAt(now);
        return new SiteDecorationAdminView(one.getId(), one.getName(), picture(one.getTopImage()), picture(one.getTopPhoneImage()),
                picture(one.getLeftImage()), picture(one.getRightImage()),
                one.getLeftDown(), one.getLeftAcross(), one.getRightDown(), one.getRightAcross(),
                displayTime.periodStart(one.getStartsAt()), displayTime.periodEnd(one.getEndsAt()),
                displayTime.toInput(one.getStartsAt()), displayTime.toInput(one.getEndsAt()), one.isActive(), status.name(),
                status == ShowingStatus.LIVE && one != shown ? COVERED : null);
    }

    private Picture picture(String image) {
        return image == null ? null : new Picture(image, pictures.urlOf(image));
    }
}
