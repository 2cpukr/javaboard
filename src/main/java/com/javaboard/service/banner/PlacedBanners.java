package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.LinkUrls;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.Instant;

/**
 * Image banners a module puts up by itself, without an administrator at the screen (one sold on the site and paid for).
 * On the admin screens they are banners like any other, but for those {@link BannerSales} names. Each keeps a copy of the module's picture, so deleting the banner
 * there leaves the module's own. Joins the module's transaction; audited as done by the site.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PlacedBanners {

    private final BannerRepository banners;
    private final BannerGroupAdminService groups;
    private final BannerImageStore images;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    PlacedBanners(BannerRepository banners, BannerGroupAdminService groups, BannerImageStore images, AuditRecorder auditRecorder,
                  ApplicationEventPublisher events) {
        this.banners = banners;
        this.groups = groups;
        this.images = images;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** What a banner shows: a stored picture ({@link BannerImageStore}), its description and where it leads. */
    public record Picture(String imageFile, String imageAlt, String linkUrl) {
    }

    /** Puts up a banner from {@code startsAt} until {@code endsAt}, taking turns evenly with the group's others; its id. */
    public Long place(Long groupId, String name, Picture picture, Instant startsAt, Instant endsAt) {
        var banner = new Banner(groups.find(groupId), name);
        banner.place(banner.getGroup(), name, BannerDevice.ALL, startsAt, endsAt, 0, Banner.EVEN_SHARE, true);
        show(banner, picture);
        banners.saveAndFlush(banner);
        changed(AuditAction.BANNER_CREATE, banner.getId());
        return banner.getId();
    }

    /** Shows another picture from now on; false when an administrator has deleted the banner. */
    public boolean change(Long id, Picture picture) {
        return banners.findById(id).map(banner -> {
            var before = banner.getImageFile();
            show(banner, picture);
            images.deleteAfterCommit(before);
            changed(AuditAction.BANNER_UPDATE, id);
            return true;
        }).orElse(false);
    }

    /** Takes it off the site, its counts stay; nothing happens when it is off or deleted already. */
    public void takeDown(Long id) {
        banners.findById(id).filter(banner -> banner.turn(false)).ifPresent(banner -> changed(AuditAction.BANNER_UPDATE, id));
    }

    private void show(Banner banner, Picture picture) {
        banner.showImage(copy(picture.imageFile()), picture.imageAlt(), LinkUrls.checked(picture.linkUrl()), true);
    }

    private String copy(String imageFile) {
        var image = images.find(imageFile)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "imageFile", "배너 이미지가 없습니다."));
        try {
            return images.storeWithSmaller(Files.readAllBytes(image.path()), ImageType.byExtension(imageFile).orElseThrow());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void changed(AuditAction action, Long id) {
        auditRecorder.recordSystemAction(action, String.valueOf(id), "type=IMAGE");
        events.publishEvent(new BannersChangedEvent());
    }
}
