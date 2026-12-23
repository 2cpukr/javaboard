package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.domain.collection.PostCollectionImage.Kind;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionImageRepository;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.ImageUploads;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A collection's logo, banner and footer pictures: checked, counted against the member's daily upload quota and stored
 * like any picture a member uploads ({@link ImageUploads}). A new logo or banner replaces the old one. They are sent to
 * whoever may open the collection ({@link CollectionDirectory}).
 */
@Service
public class CollectionImages {

    /** The kind of {@link ThumbnailQueue} jobs of these pictures. */
    public static final String THUMBNAILS = "COLLECTION";
    static final long MAX_BYTES = 5L * 1024 * 1024;
    /** Footer pictures not in a saved footer a member may have at once. */
    static final int MAX_LOOSE = 20;

    private final PostCollectionImageRepository images;
    private final PostCollectionRepository collections;
    private final CollectionDirectory directory;
    private final CollectionEditor editor;
    private final ImageUploads uploads;
    private final AttachmentStore store;
    private final AttachmentLimits limits;
    private final ThumbnailQueue thumbnails;

    public CollectionImages(PostCollectionImageRepository images, PostCollectionRepository collections,
                            CollectionDirectory directory, CollectionEditor editor, ImageUploads uploads,
                            AttachmentStore store, AttachmentLimits limits, ThumbnailQueue thumbnails) {
        this.images = images;
        this.collections = collections;
        this.directory = directory;
        this.editor = editor;
        this.uploads = uploads;
        this.store = store;
        this.limits = limits;
        this.thumbnails = thumbnails;
    }

    public long maxBytes() {
        return Math.min(MAX_BYTES, limits.serverMaxBytes());
    }

    static String url(Long imageId) {
        return "/collections/images/" + imageId;
    }

    /** The new logo or banner (400 on {@code file} when it is not a picture we take). */
    @Transactional
    public void replace(Long memberId, Kind kind, MultipartFile file) {
        replace(editor.of(memberId), memberId, kind, file);
    }

    /** {@code uploaderId}: whose daily upload quota it counts against. */
    @Transactional
    public void replace(CollectionChanger changer, Long uploaderId, Kind kind, MultipartFile file) {
        changer.change(name(kind), collection -> {
            var old = images.findByCollectionIdAndKind(collection.getId(), kind);
            store(collection, uploaderId, kind, file);
            delete(old);
        });
    }

    @Transactional
    public void remove(Long memberId, Kind kind) {
        remove(editor.of(memberId), kind);
    }

    @Transactional
    public void remove(CollectionChanger changer, Kind kind) {
        changer.change(name(kind) + " removed",
                collection -> delete(images.findByCollectionIdAndKind(collection.getId(), kind)));
    }

    private static String name(Kind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }

    /** A picture put into the footer's editor, kept a day unless the footer is saved with it. */
    @Transactional
    public UploadedImage uploadForFooter(Long memberId, MultipartFile file) {
        return uploadForFooter(editor.of(memberId), memberId, file);
    }

    @Transactional
    public UploadedImage uploadForFooter(CollectionChanger changer, Long uploaderId, MultipartFile file) {
        var uploaded = new UploadedImage[1];
        changer.change("footer picture", collection -> {
            if (images.countByCollectionIdAndInUseFalse(collection.getId()) >= MAX_LOOSE) {
                throw new BusinessException(HttpStatus.CONFLICT, "저장하지 않은 그림이 너무 많습니다. 꼬리말을 저장한 뒤 다시 올려 주세요.");
            }
            var image = store(collection, uploaderId, Kind.FOOTER, file);
            uploaded[0] = new UploadedImage(image.getId(), url(image.getId()), image.shownWidth(), image.shownHeight());
        });
        return uploaded[0];
    }

    private PostCollectionImage store(PostCollection collection, Long uploaderId, Kind kind, MultipartFile file) {
        var image = images.save(new PostCollectionImage(collection.getId(), kind,
                uploads.store(file, uploaderId, maxBytes(), "file")));
        thumbnails.later(THUMBNAILS, image.getId(), image.storedFile(), kind.maxWidth());
        return image;
    }

    /** Keeps the footer's pictures {@code shown} and deletes the others. */
    void keepInFooter(PostCollection collection, Set<Long> shown) {
        var all = images.findByCollectionIdAndKind(collection.getId(), Kind.FOOTER);
        all.stream().filter(image -> shown.contains(image.getId())).forEach(PostCollectionImage::use);
        delete(all.stream().filter(image -> !shown.contains(image.getId())).toList());
    }

    List<PostCollectionImage> ofFooter(PostCollection collection) {
        return images.findByCollectionIdAndKind(collection.getId(), Kind.FOOTER);
    }

    /**
     * A picture to whoever may open its collection; one not in a saved footer only to its member, or for the site's to
     * its manager and to a top administrator ({@code anySite}).
     */
    @Transactional(readOnly = true)
    public FileToSend send(Long imageId, Long viewerId, boolean anySite) {
        return images.findById(imageId).filter(image -> collections.findById(image.getCollectionId())
                        .filter(collection -> directory.changes(collection, viewerId, anySite)
                                || image.isInUse() && directory.visible(collection, viewerId)).isPresent())
                .flatMap(image -> store.picture(image.getStoredName(), image.getThumbnailName(), false, "collection-" + imageId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "이미지를 찾을 수 없습니다."));
    }

    /** Every picture of a collection that is going. */
    @Transactional
    public void deleteAll(PostCollection collection) {
        delete(images.findByCollectionId(collection.getId()));
    }

    /** Deletes pictures and, once the transaction commits, their files. */
    void delete(List<PostCollectionImage> gone) {
        if (!gone.isEmpty()) {
            images.deleteAllInBatch(gone);
            gone.forEach(image -> LocalFiles.deleteAfterCommit(store.paths(image.getStoredName(), image.getThumbnailName())));
        }
    }
}
