package com.javaboard.service.logo;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.ImageType;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.domain.logo.SiteLogo;
import com.javaboard.dto.logo.SiteLogoAdminView;
import com.javaboard.dto.logo.SiteLogoImageView;
import com.javaboard.dto.logo.SiteLogoRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.logo.SiteLogoRepository;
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
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * The logos ({@code site_logos}) that take the place of the site's own for a period ({@link SiteLogos}), on the admin
 * menu {@value #MENU}. A picture is redrawn as a PNG no larger than a header needs. Copied logos share a picture, so none is
 * deleted here: the nightly cleanup of the folder removes the ones no logo uses ({@link LogoPicturesInUse}). Every
 * change is audited in the same transaction and shows on the site at once.
 */
@Service
public class SiteLogoAdminService {

    public static final String MENU = "site-logos";

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    /** Three times the tallest header's logo, for sharp screens; a wider picture is drawn less tall. */
    static final int HEIGHT = 168;
    static final int WIDTH = 900;
    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);
    private static final String COVERED = "다른 로고에 가려짐";

    /** What shows or will show by its start, then what ended, the latest first. */
    private static final Comparator<SiteLogo> BY_START =
            Comparator.comparing(SiteLogo::getStartsAt, Comparator.nullsFirst(Comparator.naturalOrder()));

    private final SiteLogoRepository logos;
    private final SiteIconStore pictures;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;

    public SiteLogoAdminService(SiteLogoRepository logos, SiteIconStore pictures, AuditRecorder auditRecorder,
                                DisplayTime displayTime, ApplicationEventPublisher events) {
        this.logos = logos;
        this.pictures = pictures;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<SiteLogoAdminView> findAll() {
        var now = Instant.now();
        var all = logos.findAll();
        var shown = SiteLogos.shown(all, now).orElse(null);
        Comparator<SiteLogo> order = Comparator.comparing(logo -> ended(logo, now));
        return all.stream().sorted(order.thenComparing((a, b) -> ended(a, now)
                        ? b.getEndsAt().compareTo(a.getEndsAt()) : BY_START.compare(a, b)).thenComparing(SiteLogo::getId))
                .map(logo -> toView(logo, now, shown)).toList();
    }

    /** Keeps an uploaded picture redrawn for the header; a small one is not enlarged. */
    public SiteLogoImageView upload(MultipartFile file) {
        var picture = UploadedPicture.read(file, "로고", MAX_BYTES, ACCEPTED, WIDTH, HEIGHT);
        var drawn = UploadedPicture.fit(picture, Math.min(WIDTH, picture.getWidth()), Math.min(HEIGHT, picture.getHeight()), 0, 0);
        String name = pictures.store(UploadedPicture.png(drawn), ImageType.PNG);
        return new SiteLogoImageView(name, pictures.urlOf(name));
    }

    @Transactional
    public SiteLogoAdminView create(SiteLogoRequest request) {
        var logo = new SiteLogo();
        apply(logo, request);
        logo = logos.saveAndFlush(logo);
        changed(AuditAction.SITE_LOGO_CREATE, logo.getId(), null);
        return toView(logo);
    }

    @Transactional
    public SiteLogoAdminView update(Long id, SiteLogoRequest request) {
        var logo = find(id);
        apply(logo, request);
        changed(AuditAction.SITE_LOGO_UPDATE, id, null);
        return toView(logo);
    }

    /** Switches a logo on or off (the list's switch); nothing happens when it is so already. */
    @Transactional
    public void turn(Long id, boolean on) {
        if (find(id).turn(on)) {
            changed(AuditAction.SITE_LOGO_UPDATE, id, "active=" + on);
        }
    }

    @Transactional
    public void delete(Long id) {
        logos.delete(find(id));
        changed(AuditAction.SITE_LOGO_DELETE, id, null);
    }

    private SiteLogo find(Long id) {
        return logos.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "로고를 찾을 수 없습니다."));
    }

    private void apply(SiteLogo logo, SiteLogoRequest request) {
        var period = new ShowingPeriod(displayTime.toInstant(request.startsAt()), displayTime.toInstant(request.endsAt()));
        requirePicture("imageFile", request.imageFile());
        if (request.phoneImageFile() != null) {
            requirePicture("phoneImageFile", request.phoneImageFile());
        }
        logo.show(request.name(), request.imageFile(), request.phoneImageFile(), period.startsAt(), period.endsAt(), request.active());
    }

    private void requirePicture(String field, String imageFile) {
        if (!pictures.exists(imageFile)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "그림을 다시 올려 주세요.");
        }
    }

    private void changed(AuditAction action, Long id, String detail) {
        auditRecorder.recordAdminAction(action, String.valueOf(id), detail);
        events.publishEvent(new SiteLogosChangedEvent());
    }

    private static boolean ended(SiteLogo logo, Instant now) {
        return SiteLogos.statusOf(logo, now) == ShowingStatus.ENDED;
    }

    private SiteLogoAdminView toView(SiteLogo logo) {
        return toView(logo, Instant.now(), logo);
    }

    private SiteLogoAdminView toView(SiteLogo logo, Instant now, SiteLogo shown) {
        var status = SiteLogos.statusOf(logo, now);
        String phone = logo.getPhoneImageFile();
        return new SiteLogoAdminView(logo.getId(), logo.getName(), logo.getImageFile(), pictures.urlOf(logo.getImageFile()),
                phone, phone == null ? null : pictures.urlOf(phone),
                displayTime.periodStart(logo.getStartsAt()), displayTime.periodEnd(logo.getEndsAt()),
                displayTime.toInput(logo.getStartsAt()), displayTime.toInput(logo.getEndsAt()), logo.isActive(), status.name(),
                status == ShowingStatus.LIVE && logo != shown ? COVERED : null);
    }
}
