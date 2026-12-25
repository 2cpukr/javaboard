package com.javaboard.service.message;

import com.javaboard.domain.message.Message;
import com.javaboard.domain.message.MessagePhoto;
import com.javaboard.dto.message.MessagePhotoView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.message.MessagePhotoRepository;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.repository.message.MessageSummaryRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentNames;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.attachment.ImageUploads;
import com.javaboard.service.attachment.StoredFiles;
import com.javaboard.service.common.ByteSizes;
import com.javaboard.service.storage.FileToSend;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The photos of messages ({@link MessagePhotoSettings}): kept once for a sending to several members
 * ({@link Message#getPhotoGroupId()}), shown only to the sender and the receivers while the message is in their box, and
 * deleted with the last message that has them.
 */
@Service
public class MessagePhotos {

    /** The {@code ThumbnailQueue} kind of these photos. */
    public static final String THUMBNAILS = "MESSAGE";

    /** The messages of these photo groups were deleted by a bulk statement ({@link MessageMemberCleaner}). */
    record MessagesGone(List<Long> groupIds) {
    }

    private final MessagePhotoRepository photos;
    private final MessageRepository messages;
    private final MessageSummaryRepository summaries;
    private final MessagePhotoSettings settings;
    private final ImageUploads uploads;
    private final AttachmentLimits limits;
    private final AttachmentStore store;
    private final StoredFiles files;

    public MessagePhotos(MessagePhotoRepository photos, MessageRepository messages, MessageSummaryRepository summaries,
                         MessagePhotoSettings settings, ImageUploads uploads, AttachmentLimits limits,
                         AttachmentStore store, StoredFiles files) {
        this.photos = photos;
        this.messages = messages;
        this.summaries = summaries;
        this.settings = settings;
        this.uploads = uploads;
        this.limits = limits;
        this.store = store;
        this.files = files;
    }

    /** The most photos a message may carry; 0: none may be sent. */
    public int maxCount() {
        return settings.maxCount();
    }

    /** How large one photo may be. */
    public long maxBytes() {
        return Math.min(settings.maxBytes(), limits.serverMaxBytes());
    }

    /** {@link #maxBytes()} as people read it: "10MB". */
    public String maxSize() {
        return ByteSizes.format(maxBytes());
    }

    /** Refuses photos while they are switched off (400), or too many (on {@code files}); each one is checked when stored. */
    void check(List<MultipartFile> chosen) {
        int most = maxCount();
        if (chosen.size() <= most) {
            return;
        }
        if (most == 0) {
            // The form has no photos to show it at.
            throw new BusinessException(HttpStatus.BAD_REQUEST, "쪽지에 사진을 붙일 수 없습니다.");
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "files", "사진은 " + most + "장까지 붙일 수 있습니다.");
    }

    /** Stores the photos of one sending for all its messages (just saved), in the sending's transaction. */
    void attach(Long senderId, List<Message> sent, List<MultipartFile> chosen) {
        if (chosen.isEmpty()) {
            return;
        }
        Long group = sent.getFirst().getId();
        sent.forEach(message -> message.withPhotos(group));
        long maxBytes = maxBytes();
        for (var file : chosen) {
            var stored = uploads.store(file, senderId, maxBytes, "files");
            // Only the small copy is needed: a message shows a tiny picture, and opening it shows the photo itself.
            files.keep(photos, THUMBNAILS, new MessagePhoto(group, AttachmentNames.clean(file.getOriginalFilename()), stored),
                    AttachmentStore.SMALL_WIDTH);
        }
    }

    /** The photos of a message its viewer has opened. */
    @Transactional(readOnly = true)
    public List<MessagePhotoView> of(Long messageId, Long groupId) {
        if (groupId == null) {
            return List.of();
        }
        return photos.findByGroupIdOrderById(groupId).stream().map(photo -> new MessagePhotoView(photo.getId(),
                photo.getOriginalName(), ByteSizes.format(photo.getFileSize()), photo.getImageWidth(),
                photo.getImageHeight(), "/messages/" + messageId + "/photos/" + photo.getId())).toList();
    }

    /**
     * A photo of a message in {@code userId}'s boxes. Anything else (another member's message, one they removed, a photo of
     * another message) is the same 404.
     */
    @Transactional(readOnly = true)
    public FileToSend send(Long userId, Long messageId, Long photoId, boolean small) {
        return summaries.findById(messageId).filter(message -> message.inBoxOf(userId) && message.hasPhotos())
                .flatMap(message -> photos.findByIdAndGroupId(photoId, message.getPhotoGroupId()))
                .flatMap(photo -> file(photo, small))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다."));
    }

    private Optional<FileToSend> file(MessagePhoto photo, boolean small) {
        return small ? store.picture(photo.getStoredName(), photo.getThumbnailName(), true, "photo")
                : store.find(photo.getStoredName())
                        .map(path -> new FileToSend(path, photo.getOriginalName(), photo.getImageType().mediaType()));
    }

    @EventListener
    void onMessagesGone(MessagesGone event) {
        release(event.groupIds());
    }

    /**
     * After messages were deleted: deletes the photos no message has any more. The photos are locked first, so when the
     * last two messages go at the same moment the second one sees that the first is gone.
     */
    void release(Collection<Long> groupIds) {
        var groups = new HashSet<>(groupIds);
        groups.removeIf(Objects::isNull);
        if (groups.isEmpty()) {
            return;
        }
        var kept = photos.lockByGroups(groups);
        var used = new HashSet<>(messages.photoGroupsAmong(groups));
        files.delete(photos, kept.stream().filter(photo -> !used.contains(photo.getGroupId())).toList());
    }
}
