package com.javaboard.service.attachment;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.CommentImage;
import com.javaboard.repository.board.CommentImageRepository;
import com.javaboard.service.board.comment.CommentPhotoStore;
import com.javaboard.service.storage.FileToSend;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.Optional;

/** Comments' photos kept like attachments (random names outside the web folders, a smaller copy of wide ones). */
@Component
class CommentPhotos implements CommentPhotoStore {

    private final CommentImageRepository images;
    private final ImageUploads uploads;
    private final AttachmentLimits limits;
    private final AttachmentStore store;
    private final StoredFiles files;

    CommentPhotos(CommentImageRepository images, ImageUploads uploads, AttachmentLimits limits, AttachmentStore store,
                  StoredFiles files) {
        this.images = images;
        this.uploads = uploads;
        this.limits = limits;
        this.store = store;
        this.files = files;
    }

    @Override
    public Long store(Board board, Long memberId, MultipartFile file) {
        int width = board.getAttachments().imageWidth();
        var stored = uploads.store(file, memberId, limits.maxBytes(board.getAttachments()), "photo");
        return keep(new CommentImage(stored), width);
    }

    @Override
    public void delete(Collection<Long> imageIds) {
        files.delete(images, images.findAllById(imageIds));
    }

    @Override
    public Long duplicate(Long imageId, int imageWidth) {
        return images.findById(imageId).flatMap(files::copy).map(file -> keep(new CommentImage(file), imageWidth)).orElse(null);
    }

    @Override
    public Optional<FileToSend> send(Long imageId, boolean small, String baseName) {
        return images.findById(imageId)
                .flatMap(image -> store.picture(image.getStoredName(), image.getThumbnailName(), small, baseName));
    }

    @Override
    public Optional<FileToSend> original(Long imageId, String baseName) {
        return images.findById(imageId).flatMap(image -> store.picture(image.getStoredName(), null, false, baseName));
    }

    /** Saves the photo's row; its smaller copies are made once the comment is saved. */
    private Long keep(CommentImage image, int width) {
        return files.keep(images, ThumbnailTarget.COMMENT, image, width).getId();
    }
}
