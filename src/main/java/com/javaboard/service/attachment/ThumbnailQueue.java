package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.ThumbnailJob;
import com.javaboard.repository.attachment.ThumbnailJobRepository;
import com.javaboard.service.storage.LocalFiles;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.StatusGauge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Smaller copies of pictures made later (V58 {@code thumbnail_jobs}): a picture uploaded while every copy slot was busy
 * ({@link ThumbnailSlots}) is saved as it is and queued here in the upload's transaction ({@link #later}). A scheduled
 * task ({@code javaboard.attachment.thumbnail-queue-interval}) takes the oldest jobs one at a time while a slot is free,
 * makes the copy and puts it on the file's row ({@link ThumbnailTarget}). The queue is in the database, so it survives
 * a restart and servers share it: a server claims a job first, and a claim older than {@link #CLAIM_FOR} (the server
 * stopped) is taken again. A picture that cannot be decoded, or failed {@link #MAX_ATTEMPTS} times, is dropped and
 * stays shown as uploaded.
 */
@Component
public class ThumbnailQueue implements StatusGauge {

    static final Duration CLAIM_FOR = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 3;
    private static final int BATCH = 20;
    private static final Logger log = LoggerFactory.getLogger(ThumbnailQueue.class);

    private final ThumbnailJobRepository jobs;
    private final AttachmentStore store;
    private final Map<String, ThumbnailTarget> targets;
    private final TransactionTemplate transaction;

    public ThumbnailQueue(ThumbnailJobRepository jobs, AttachmentStore store, List<ThumbnailTarget> targets,
                          PlatformTransactionManager transactions) {
        this.jobs = jobs;
        this.store = store;
        this.targets = targets.stream().collect(Collectors.toUnmodifiableMap(ThumbnailTarget::kind, Function.identity()));
        this.transaction = new TransactionTemplate(transactions);
    }

    /** Queues the copy of a just saved picture that should have one and has none (in the saving transaction). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void later(String kind, Long fileId, StoredFile file, int maxWidth) {
        if (store.wantsThumbnail(file, maxWidth) && !jobs.existsByKindAndFileId(kind, fileId)) {
            jobs.save(new ThumbnailJob(kind, fileId, maxWidth));
        }
    }

    @JobLabel("미뤄 둔 사진 사본 만들기")
    @Scheduled(fixedDelayString = "${javaboard.attachment.thumbnail-queue-interval:30s}")
    public void work() {
        while (true) {
            var waiting = jobs.findWaiting(Instant.now().minus(CLAIM_FOR), Limit.of(BATCH));
            if (waiting.isEmpty()) {
                return;
            }
            for (var job : waiting) {
                if (!process(job)) {
                    return;
                }
            }
        }
    }

    /** Makes one job's copy; false when no copy slot was free (try again next time). */
    private boolean process(ThumbnailJob job) {
        var now = Instant.now();
        Integer claimed = transaction.execute(status -> jobs.claim(job.getId(), now, now.minus(CLAIM_FOR)));
        if (claimed == null || claimed == 0) {
            return true;
        }
        var target = targets.get(job.getKind());
        var file = target == null ? null : target.file(job.getFileId()).orElse(null);
        if (file == null || job.getAttempts() + 1 > MAX_ATTEMPTS || !store.wantsThumbnail(file, job.getMaxWidth())) {
            finish(job);
            return true;
        }
        var made = store.thumbnailNow(file, job.getMaxWidth());
        if (!made.ran()) {
            transaction.executeWithoutResult(status -> jobs.release(job.getId()));
            return false;
        }
        if (made.value() == null) {
            log.warn("Could not make the smaller copy of a {} picture {}; it stays shown as uploaded",
                    job.getKind(), job.getFileId());
            finish(job);
            return true;
        }
        try {
            Boolean attached = transaction.execute(status -> {
                jobs.deleteById(job.getId());
                return target.attach(job.getFileId(), made.value());
            });
            if (!Boolean.TRUE.equals(attached)) {
                LocalFiles.delete(store.paths(made.value(), null));
            }
        } catch (RuntimeException e) {
            LocalFiles.delete(store.paths(made.value(), null));
            throw e;
        }
        return true;
    }

    private void finish(ThumbnailJob job) {
        transaction.executeWithoutResult(status -> jobs.deleteById(job.getId()));
    }

    @Override
    public List<Reading> readings() {
        long waiting = jobs.count();
        return List.of(new Reading("미뤄 둔 사진 사본", waiting + "개",
                "업로드가 몰려 바로 못 만든 작은 사본. 서버가 한가할 때 만듭니다", waiting > 0));
    }
}
