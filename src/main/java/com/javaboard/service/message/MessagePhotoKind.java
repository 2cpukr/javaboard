package com.javaboard.service.message;

import com.javaboard.domain.message.MessagePhoto;
import com.javaboard.repository.message.MessagePhotoRepository;
import com.javaboard.service.attachment.StoredFileKind;
import org.springframework.stereotype.Component;

/** Photos sent with messages. */
@Component
class MessagePhotoKind extends StoredFileKind<MessagePhoto> {

    MessagePhotoKind(MessagePhotoRepository files) {
        super(MessagePhotos.THUMBNAILS, files);
    }
}
