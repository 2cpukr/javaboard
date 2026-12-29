package com.javaboard.repository.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.repository.attachment.StoredFileRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface DailyVotePhotoRepository extends StoredFileRepository<DailyVotePhoto> {

    List<DailyVotePhoto> findByCandidateId(Long candidateId);

    List<DailyVotePhoto> findByCandidateIdAndSide(Long candidateId, VoteChoice side);

    List<DailyVotePhoto> findByQuestionId(Long questionId);

    List<DailyVotePhoto> findByQuestionIdAndSide(Long questionId, VoteChoice side);

    List<DailyVotePhoto> findByQuestionIdIsNotNull();

    boolean existsByCandidateIdAndSide(Long candidateId, VoteChoice side);

    boolean existsByVoteIdAndSide(Long voteId, VoteChoice side);

    boolean existsByCandidateIdAndByAuthorTrue(Long candidateId);

    /** Those of these candidates, and the vote's own. */
    @Query("select p from DailyVotePhoto p where p.voteId = :vote or p.candidateId in :candidates")
    List<DailyVotePhoto> shown(@Param("vote") Long vote, @Param("candidates") Collection<Long> candidates);

    @Query("select p from DailyVotePhoto p where p.candidateId in (select c.id from DailyVoteCandidate c where c.authorId = :author)")
    List<DailyVotePhoto> ofAuthor(@Param("author") Long author);

    /** Those of no waiting or missed candidate and not of the vote that hangs ({@code candidate} and {@code vote}, 0 for none). */
    @Query("select p from DailyVotePhoto p where p.voteId is not null and p.voteId <> :vote or p.candidateId is not null "
            + "and p.candidateId <> :candidate and p.candidateId not in (select c.id from DailyVoteCandidate c "
            + "where c.status in (com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.WAITING, "
            + "com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status.MISSED))")
    List<DailyVotePhoto> over(@Param("vote") Long vote, @Param("candidate") Long candidate);
}
