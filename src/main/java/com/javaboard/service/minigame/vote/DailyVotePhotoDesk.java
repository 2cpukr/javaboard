package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVotePhotoChange;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * What an administrator does with the photos of either side while the vote stays: puts one there, changes it or takes it away, also on
 * a question of the stock while it hangs.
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

    /** On a candidate that waits or hangs. What an administrator puts there gives its member no points. */
    @Transactional
    public void changeOfCandidate(Long adminUserId, Long candidateId, List<DailyVotePhotoChange> changes) {
        game.requireOn();
        // Locked, so it is not hung and paid for at the same moment.
        var candidate = candidates.findLocked(candidateId).filter(found -> !found.isHidden() && (found.isWaiting() || picker.isHung(candidateId)))
                .orElseThrow(DailyVoteCandidates::gone);
        boolean paid = photos.byAuthor(candidateId);
        change(changes, side -> photos.onCandidate(candidateId, side), "candidate=" + candidateId,
                (side, file) -> photos.putOnCandidate(candidateId, side, adminUserId, false, file));
        // What its member got for theirs while it hangs is taken back once none of theirs is left.
        if (paid && !photos.byAuthor(candidateId)) {
            picker.running().filter(vote -> candidateId.equals(vote.getCandidateId()))
                    .ifPresent(vote -> points.photoTakenDown(vote.getVoteDate(), candidate.getAuthorId()));
        }
    }

    /** On the vote of now; one that came from a candidate has the candidate's. */
    @Transactional
    public void changeOfVote(Long adminUserId, Long voteId, List<DailyVotePhotoChange> changes) {
        game.requireOn();
        var vote = picker.running().filter(now -> now.getId().equals(voteId)).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "vs가 바뀌었습니다. 다시 해 주세요."));
        if (vote.getCandidateId() != null) {
            changeOfCandidate(adminUserId, vote.getCandidateId(), changes);
            return;
        }
        change(changes, side -> photos.onVote(voteId, side), "vote=" + voteId,
                (side, file) -> photos.putOnStockVote(voteId, side, adminUserId, file));
    }

    private void change(List<DailyVotePhotoChange> changes, Function<VoteChoice, Optional<DailyVotePhoto>> now, String on,
                        BiConsumer<VoteChoice, MultipartFile> put) {
        for (var change : changes) {
            if (!change.isNew() && !change.gone()) {
                continue;
            }
            var there = now.apply(change.side());
            if (!Objects.equals(there.map(DailyVotePhoto::getId).orElse(null), change.seen())) {
                throw new BusinessException(HttpStatus.CONFLICT, "그사이 사진이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요.");
            }
            there.ifPresent(photo -> {
                photos.delete(photo);
                auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_PHOTO_REMOVE, String.valueOf(photo.getId()));
            });
            if (change.isNew()) {
                put.accept(change.side(), change.file());
                auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_PHOTO, on + " side=" + change.side());
            }
        }
    }
}
