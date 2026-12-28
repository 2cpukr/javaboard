package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.repository.minigame.vote.DailyVotePhotoRepository;
import com.javaboard.service.attachment.StoredFileKind;
import org.springframework.stereotype.Component;

/** The daily votes' photos. */
@Component
class DailyVotePhotoKind extends StoredFileKind<DailyVotePhoto> {

    DailyVotePhotoKind(DailyVotePhotoRepository files) {
        super(DailyVotePhotos.THUMBNAILS, files);
    }
}
