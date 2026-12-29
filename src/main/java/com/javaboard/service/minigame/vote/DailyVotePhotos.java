package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVotePhotoChange;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVotePhotoRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.attachment.ImageUploads;
import com.javaboard.service.attachment.StoredFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** The daily votes' photos, stored like any picture a member uploads ({@link ImageUploads}) and deleted with their files. */
@Component
public class DailyVotePhotos {

    private static final Logger log = LoggerFactory.getLogger(DailyVotePhotos.class);

    /** The {@code ThumbnailQueue} kind of these photos. */
    public static final String THUMBNAILS = "VOTE";
    /** The form's box, where a refusal is told, before the side: {@code filesA}, {@code filesB}. */
    static final String FIELD = "files";
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final int MAX_WIDTH = 1200;

    /** The member's candidates are about to be deleted ({@link DailyVoteMemberCleaner}). */
    record MemberGone(Long memberId) {
    }

    private final DailyVoteGame game;
    private final DailyVotePhotoRepository photos;
    private final DailyVoteCandidateRepository candidates;
    private final ImageUploads uploads;
    private final AttachmentLimits limits;
    private final AttachmentStore store;
    private final StoredFiles files;

    public DailyVotePhotos(DailyVoteGame game, DailyVotePhotoRepository photos, DailyVoteCandidateRepository candidates,
                           ImageUploads uploads, AttachmentLimits limits,
                           AttachmentStore store, StoredFiles files) {
        this.game = game;
        this.photos = photos;
        this.candidates = candidates;
        this.uploads = uploads;
        this.limits = limits;
        this.store = store;
        this.files = files;
    }

    public long maxBytes() {
        return Math.min(MAX_BYTES, limits.serverMaxBytes());
    }

    /** {@code uploaderId}: whose daily upload quota it counts against. */
    @Transactional(propagation = Propagation.MANDATORY)
    void putOnCandidate(Long candidateId, VoteChoice side, Long uploaderId, boolean byAuthor, MultipartFile file) {
        keep(DailyVotePhoto.ofCandidate(candidateId, side, byAuthor, uploads.store(file, uploaderId, maxBytes(), FIELD + side)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void putOnStockVote(Long voteId, VoteChoice side, Long uploaderId, MultipartFile file) {
        keep(DailyVotePhoto.ofStockVote(voteId, side, uploads.store(file, uploaderId, maxBytes(), FIELD + side)));
    }

    /** Puts an administrator's new photos on a kept question and takes off those that go. */
    @Transactional(propagation = Propagation.MANDATORY)
    void changeOfQuestion(Long questionId, Long uploaderId, List<DailyVotePhotoChange> changes) {
        for (var photo : changes) {
            if (photo.isNew() || photo.gone()) {
                files.delete(photos, photos.findByQuestionIdAndSide(questionId, photo.side()));
            }
            if (photo.isNew()) {
                keep(DailyVotePhoto.ofQuestion(questionId, photo.side(),
                        uploads.store(photo.file(), uploaderId, maxBytes(), FIELD + photo.side())));
            }
        }
    }

    /** The vote gets copies of its question's photos, which stay for when it waits again; it hangs without one that cannot be copied. */
    @Transactional(propagation = Propagation.MANDATORY)
    void copyToVote(Long questionId, Long voteId) {
        for (var photo : photos.findByQuestionId(questionId)) {
            try {
                files.copy(photo).ifPresent(copy -> keep(DailyVotePhoto.ofStockVote(voteId, photo.getSide(), copy)));
            } catch (UncheckedIOException e) {
                log.warn("A vs B is hung without photo {} of its question", photo.getId(), e);
            }
        }
    }

    private void keep(DailyVotePhoto photo) {
        files.keep(photos, THUMBNAILS, photo, MAX_WIDTH);
    }

    /** Those of these candidates and of the vote that hangs. */
    List<DailyVotePhoto> shown(DailyVote vote, Collection<Long> candidateIds) {
        return photos.shown(vote.getId(), candidateIds);
    }

    Optional<DailyVotePhoto> find(Long id) {
        return photos.findById(id);
    }

    List<DailyVotePhoto> ofCandidate(Long candidateId) {
        return photos.findByCandidateId(candidateId);
    }

    List<DailyVotePhoto> ofQuestions() {
        return photos.findByQuestionIdIsNotNull();
    }

    boolean onCandidate(Long candidateId, VoteChoice side) {
        return photos.existsByCandidateIdAndSide(candidateId, side);
    }

    boolean onVote(Long voteId, VoteChoice side) {
        return photos.existsByVoteIdAndSide(voteId, side);
    }

    /** Whether its member put up either one. */
    boolean byAuthor(Long candidateId) {
        return photos.existsByCandidateIdAndByAuthorTrue(candidateId);
    }

    /**
     * To everyone, as the page is, but of a closed candidate only to its member ({@code viewer}, {@code null} for visitors)
     * and to administrators; not of a kept question ({@link #sendOfQuestion}). 404 while the game is off.
     */
    @Transactional(readOnly = true)
    public FileToSend send(Long id, boolean small, Long viewer, boolean administrator) {
        game.requireOn();
        return photos.findById(id).filter(photo -> photo.getQuestionId() == null).filter(photo -> administrator || photo.getCandidateId() == null
                        || candidates.findById(photo.getCandidateId())
                        .filter(candidate -> !candidate.isHidden() || candidate.getAuthorId().equals(viewer)).isPresent())
                .flatMap(photo -> picture(photo, small)).orElseThrow(DailyVotePhotos::notFound);
    }

    /** One of a kept question, for the administrators' screen, also while the game is off. */
    @Transactional(readOnly = true)
    public FileToSend sendOfQuestion(Long id, boolean small) {
        return photos.findById(id).filter(photo -> photo.getQuestionId() != null)
                .flatMap(photo -> picture(photo, small)).orElseThrow(DailyVotePhotos::notFound);
    }

    private Optional<FileToSend> picture(DailyVotePhoto photo, boolean small) {
        return store.picture(photo.getStoredName(), photo.getThumbnailName(), small, "vote-" + photo.getId());
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다.");
    }

    void delete(DailyVotePhoto photo) {
        files.delete(photos, List.of(photo));
    }

    void deleteOf(Long candidateId) {
        files.delete(photos, photos.findByCandidateId(candidateId));
    }

    void deleteOf(Long candidateId, VoteChoice side) {
        files.delete(photos, photos.findByCandidateIdAndSide(candidateId, side));
    }

    void deleteOfQuestion(Long questionId) {
        files.delete(photos, photos.findByQuestionId(questionId));
    }

    @EventListener
    void onMemberGone(MemberGone event) {
        files.delete(photos, photos.ofAuthor(event.memberId()));
    }

    /** Those of votes that are over and of candidates that are gone; {@code hung} is the vote of now. */
    void deleteOver(Optional<DailyVote> hung) {
        files.delete(photos, photos.over(hung.map(DailyVote::getId).orElse(0L), hung.map(DailyVote::getCandidateId).orElse(0L)));
    }
}
