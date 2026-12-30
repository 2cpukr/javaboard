package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;
import org.springframework.web.multipart.MultipartFile;

/**
 * What is done with one side's photo: {@code file} is a new one ({@code null} or empty for none), {@code gone}: none any more.
 * {@code seen}: the photo that was there when its form was opened, {@code null} for none or when that is not asked.
 */
public record DailyVotePhotoChange(VoteChoice side, MultipartFile file, boolean gone, Long seen) {

    public DailyVotePhotoChange(VoteChoice side, MultipartFile file, boolean gone) {
        this(side, file, gone, null);
    }


    public boolean isNew() {
        return file != null && !file.isEmpty();
    }
}
