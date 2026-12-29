package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;
import org.springframework.web.multipart.MultipartFile;

/** What a member does with one side's photo: {@code file} is a new one ({@code null} or empty for none), {@code gone}: none any more. */
public record DailyVotePhotoChange(VoteChoice side, MultipartFile file, boolean gone) {

    public boolean isNew() {
        return file != null && !file.isEmpty();
    }
}
