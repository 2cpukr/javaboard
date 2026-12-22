package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * One picture a member puts in a post or comment by itself (a web editor image, a comment's photo): only PNG, JPEG,
 * GIF and WebP recognized by their content, at most {@code maxBytes}, counted against the member's daily upload quota
 * ({@link UploadQuota}), stored like an attachment ({@link AttachmentStore}: random name, no camera or place data, its
 * smaller copies made once it is saved, {@link ThumbnailQueue}) and deleted again if the transaction rolls back. Refusals are 400s on {@code field}.
 */
@Component
public class ImageUploads {

    private final AttachmentStore store;
    private final UploadQuota quota;

    public ImageUploads(AttachmentStore store, UploadQuota quota) {
        this.store = store;
        this.quota = quota;
    }

    /** The stored picture, with its width and height known. */
    public StoredFile store(MultipartFile file, Long memberId, long maxBytes, String field) {
        if (file == null || file.isEmpty()) {
            throw refused(field, "이미지 파일을 고르세요.");
        }
        if (file.getSize() > maxBytes) {
            throw refused(field, "이미지는 " + AttachmentNames.size(maxBytes) + "까지 올릴 수 있습니다.");
        }
        try {
            if (AttachmentStore.imageType(file).isEmpty()) {
                throw refused(field, "이미지 파일(PNG, JPEG, GIF, WebP)만 올릴 수 있습니다.");
            }
            quota.use(memberId, 1, file.getSize());
            var stored = store.store(file, "image");
            var paths = store.paths(stored.storedName(), stored.thumbnailName());
            if (stored.width() == null || stored.height() == null) {
                LocalFiles.delete(paths);
                throw refused(field, "이미지 크기를 읽을 수 없습니다. 다른 이미지를 올려 주세요.");
            }
            LocalFiles.deleteOnRollback(paths);
            return stored;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store an image", e);
        }
    }

    private static BusinessException refused(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, field, message);
    }
}
