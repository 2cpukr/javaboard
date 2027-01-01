package com.javaboard.service.popup;

import com.javaboard.service.system.JobLabel;
import com.javaboard.domain.popup.PopupImage;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.popup.PopupImageRepository;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.storage.ImageDimensions;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Images put into popup bodies through the web editor, by administrators of the popup menu. Each is a
 * {@link PopupImageStore} file (checked by content) with its size, loose until the popup is saved with it and again when
 * it is saved without it; loose images are deleted a day after they were uploaded, a popup's images when it is deleted.
 * The editor shows them from {@value #ADMIN_URL}{@code /<id>}, site pages from the public image address.
 */
@Service
public class PopupImageService {

    public static final String ADMIN_URL = "/admin/popup-images";
    static final Duration LOOSE_FOR = Duration.ofDays(1);

    private final PopupImageRepository images;
    private final PopupImageStore store;

    public PopupImageService(PopupImageRepository images, PopupImageStore store) {
        this.images = images;
        this.store = store;
    }

    public long maxBytes() {
        return store.maxBytes();
    }

    @Transactional
    public UploadedImage upload(MultipartFile file) {
        var name = store.store(file);
        var path = store.find(name).orElseThrow().path();
        var size = ImageDimensions.of(path).orElse(null);
        if (size == null) {
            LocalFiles.delete(path);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "file", "이미지의 크기를 읽을 수 없습니다. 다른 파일을 고르세요.");
        }
        LocalFiles.deleteOnRollback(path);
        var image = images.save(new PopupImage(name, size.width, size.height));
        return new UploadedImage(image.getId(), ADMIN_URL + "/" + image.getId(), size.width, size.height);
    }

    /** The stored file name of an image, for the editor. */
    @Transactional(readOnly = true)
    public Optional<String> storedName(Long id) {
        return images.findById(id).map(PopupImage::getStoredName);
    }

    /**
     * Ties the images the popup shows to it. Those it no longer shows are loose again, not deleted at once: the form is
     * still open after saving, where undoing brings them back.
     */
    public void keepOnly(Long popupId, Set<Long> shown) {
        if (!shown.isEmpty()) {
            images.link(popupId, shown);
        }
        images.findByPopupId(popupId).stream().filter(image -> !shown.contains(image.getId())).forEach(PopupImage::letGo);
    }

    /** Copies the popup's images for another popup, loose until that is saved with them: old number to new one. */
    public Map<Long, Long> copies(Long popupId) {
        var copies = new HashMap<Long, Long>();
        for (var image : images.findByPopupId(popupId)) {
            var name = store.copy(image.getStoredName());
            if (name != null) {
                LocalFiles.deleteOnRollback(store.find(name).orElseThrow().path());
                copies.put(image.getId(), images.save(new PopupImage(name, image.getWidth(), image.getHeight())).getId());
            }
        }
        return copies;
    }

    public void deleteAll(Long popupId) {
        delete(images.findByPopupId(popupId));
    }

    /** The images of these popups as site pages show them: popup id to (image id to image). */
    @Transactional(readOnly = true)
    public Map<Long, Map<Long, RenderContext.ImageView>> shown(Collection<Long> popupIds) {
        var shown = new HashMap<Long, Map<Long, RenderContext.ImageView>>();
        if (!popupIds.isEmpty()) {
            for (var image : images.findByPopupIdIn(popupIds)) {
                shown.computeIfAbsent(image.getPopupId(), id -> new HashMap<>()).put(image.getId(), view(image));
            }
        }
        return shown;
    }

    /** The images a popup would show if it were saved now: its own ({@code popupId} null: a new popup) and loose ones. */
    @Transactional(readOnly = true)
    public Map<Long, RenderContext.ImageView> shownInDraft(Long popupId, Set<Long> ids) {
        return ids.isEmpty() ? Map.of() : images.findAllById(ids).stream()
                .filter(image -> image.getPopupId() == null || image.getPopupId().equals(popupId))
                .collect(Collectors.toMap(PopupImage::getId, PopupImageService::view));
    }

    private static RenderContext.ImageView view(PopupImage image) {
        return new RenderContext.ImageView(PopupImageStore.url(image.getStoredName()), image.getWidth(), image.getHeight());
    }

    @JobLabel("안 쓰는 팝업 이미지 지우기")
    @Scheduled(fixedDelayString = "${javaboard.editor.cleanup-interval:1h}")
    @Transactional
    public void removeLoose() {
        delete(images.findLooseBefore(Instant.now().minus(LOOSE_FOR)));
    }

    private void delete(List<PopupImage> unused) {
        images.deleteAll(unused);
        unused.forEach(image -> store.deleteAfterCommit(image.getStoredName()));
    }
}
