package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * What an administrator does with the photos: puts one on a side where a member put none (also on a question of the stock while it
 * hangs), and takes one down while the vote stays.
 */
@Service
public class DailyVotePhotoDesk {

    private final DailyVoteGame game;
    private final DailyVotePhotos photos;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final AuditRecorder auditRecorder;

    public DailyVotePhotoDesk(DailyVoteGame game, DailyVotePhotos photos, DailyVoteCandidateRepository candidates,
                              DailyVotePicker picker, DailyVotePoints points, AuditRecorder auditRecorder) {
        this.game = game;
        this.photos = photos;
        this.candidates = candidates;
        this.picker = picker;
        this.points = points;
        this.auditRecorder = auditRecorder;
    }

    /** On a candidate that waits or hangs. It gives its member no points. */
    @Transactional
    public void putOnCandidate(Long adminUserId, Long candidateId, VoteChoice side, MultipartFile file) {
        game.requireOn();
        candidates.findLocked(candidateId).filter(found -> !found.isHidden() && (found.isWaiting() || picker.isHung(candidateId)))
                .orElseThrow(DailyVoteCandidates::gone);
        if (photos.onCandidate(candidateId, side)) {
            throw alreadyThere();
        }
        photos.putOnCandidate(candidateId, side, adminUserId, false, file);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_PHOTO, "candidate=" + candidateId + " side=" + side);
    }

    /** On the vote of now; one that came from a candidate has the candidate's. */
    @Transactional
    public void putOnVote(Long adminUserId, Long voteId, VoteChoice side, MultipartFile file) {
        game.requireOn();
        var vote = picker.running().filter(now -> now.getId().equals(voteId)).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "vs가 바뀌었습니다. 다시 넣어 주세요."));
        if (vote.getCandidateId() != null) {
            putOnCandidate(adminUserId, vote.getCandidateId(), side, file);
            return;
        }
        if (photos.onVote(voteId, side)) {
            throw alreadyThere();
        }
        photos.putOnStockVote(voteId, side, adminUserId, file);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_PHOTO, "vote=" + voteId + " side=" + side);
    }

    /** Takes only the photo down; what its member got for it while it hangs is taken back once none of theirs is left. */
    @Transactional
    public void remove(Long photoId) {
        game.requireOn();
        var photo = photos.find(photoId).orElseThrow(DailyVotePhotoDesk::gone);
        if (photo.getCandidateId() == null) {
            photos.delete(photo);
        } else {
            // Locked, so it is not hung and paid for at the same moment.
            var candidate = candidates.findLocked(photo.getCandidateId()).orElseThrow(DailyVotePhotoDesk::gone);
            if (candidate.isHidden()) {
                throw new BusinessException(HttpStatus.CONFLICT, "비밀로 닫힌 vs입니다. 다시 연 뒤에 해 주세요.");
            }
            photos.delete(photo);
            if (photo.isByAuthor() && !photos.byAuthor(candidate.getId())) {
                picker.running().filter(vote -> candidate.getId().equals(vote.getCandidateId()))
                        .ifPresent(vote -> points.photoTakenDown(vote.getVoteDate(), candidate.getAuthorId()));
            }
        }
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_PHOTO_REMOVE, String.valueOf(photoId));
    }

    private static BusinessException alreadyThere() {
        return new BusinessException(HttpStatus.CONFLICT, "사진이 이미 있습니다. 내린 뒤에 넣어 주세요.");
    }

    private static BusinessException gone() {
        return new BusinessException(HttpStatus.CONFLICT, "이미 없어진 사진입니다.");
    }
}
