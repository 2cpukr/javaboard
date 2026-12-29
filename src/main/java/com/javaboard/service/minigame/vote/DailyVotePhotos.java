package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVotePhotoRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.attachment.ImageUploads;
import com.javaboard.service.attachment.StoredFiles;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** The daily votes' photos, stored like any picture a member uploads ({@link ImageUploads}) and deleted with their files. */
@Component
public class DailyVotePhotos {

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
     * and to administrators; 404 while the game is off.
     */
    @Transactional(readOnly = true)
    public FileToSend send(Long id, boolean small, Long viewer, boolean administrator) {
        game.requireOn();
        return photos.findById(id).filter(photo -> administrator || photo.getCandidateId() == null
                        || candidates.findById(photo.getCandidateId())
                        .filter(candidate -> !candidate.isHidden() || candidate.getAuthorId().equals(viewer)).isPresent())
                .flatMap(photo -> store.picture(photo.getStoredName(), photo.getThumbnailName(), small, "vote-" + id))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다."));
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

    @EventListener
    void onMemberGone(MemberGone event) {
        files.delete(photos, photos.ofAuthor(event.memberId()));
    }

    /** Those of votes that are over and of candidates that are gone; {@code hung} is the vote of now. */
    void deleteOver(Optional<DailyVote> hung) {
        files.delete(photos, photos.over(hung.map(DailyVote::getId).orElse(0L), hung.map(DailyVote::getCandidateId).orElse(0L)));
    }
}
