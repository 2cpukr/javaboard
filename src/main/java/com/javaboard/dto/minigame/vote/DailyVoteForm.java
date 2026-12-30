package com.javaboard.dto.minigame.vote;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.javaboard.domain.minigame.vote.VoteChoice;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** A candidate typed by a member, "A vs B" ({@code POST /games/vote/candidates}) or changed; lengths and links are {@code DailyVoteText}'s. */
public class DailyVoteForm {

    private static final String ONE_LINE = "줄바꿈이나 제어 문자는 넣을 수 없습니다.";

    @PlainText(message = ONE_LINE)
    @NoBannedWords
    private String choiceA;

    @PlainText(message = ONE_LINE)
    @NoBannedWords
    private String choiceB;

    /** The photo of each side, if any; checked where it is stored ({@code DailyVotePhotos}). */
    private MultipartFile filesA;
    private MultipartFile filesB;

    /** That side of a candidate being changed loses the photo it has. */
    private boolean photoGoneA;
    private boolean photoGoneB;

    /** The photo of that side an administrator saw when they opened the form. */
    private Long seenA;
    private Long seenB;

    public String getChoiceA() { return choiceA; }

    public void setChoiceA(String choiceA) { this.choiceA = choiceA; }

    public String getChoiceB() { return choiceB; }

    public void setChoiceB(String choiceB) { this.choiceB = choiceB; }

    public MultipartFile getFilesA() { return filesA; }

    public void setFilesA(MultipartFile filesA) { this.filesA = filesA; }

    public boolean isPhotoGoneA() { return photoGoneA; }

    public void setPhotoGoneA(boolean photoGoneA) { this.photoGoneA = photoGoneA; }

    public MultipartFile getFilesB() { return filesB; }

    public void setFilesB(MultipartFile filesB) { this.filesB = filesB; }

    public boolean isPhotoGoneB() { return photoGoneB; }

    public void setPhotoGoneB(boolean photoGoneB) { this.photoGoneB = photoGoneB; }

    public Long getSeenA() { return seenA; }

    public void setSeenA(Long seenA) { this.seenA = seenA; }

    public Long getSeenB() { return seenB; }

    public void setSeenB(Long seenB) { this.seenB = seenB; }

    /** What is to be done with the photo of either side. */
    public List<DailyVotePhotoChange> photos() {
        return List.of(new DailyVotePhotoChange(VoteChoice.A, filesA, photoGoneA, seenA), new DailyVotePhotoChange(VoteChoice.B, filesB, photoGoneB, seenB));
    }
}
