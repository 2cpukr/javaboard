package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.ThumbnailJob;
import com.javaboard.repository.attachment.ThumbnailJobRepository;
import com.javaboard.service.storage.LocalFiles;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.StatusGauge;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Smaller copies of pictures, made once the upload is saved: the upload's transaction only queues each picture (V58
 * {@code thumbnail_jobs}, {@link #later}), so it does not hold a database connection while pictures are decoded. Right
 * after the commit this server's workers make the copies, several at once within {@link ThumbnailSlots}, and put them on
 * the files' rows ({@link ThumbnailTarget}); a reader who asks for a picture meanwhile waits for it a moment
 * ({@link #await}). A scheduled task ({@code javaboard.attachment.thumbnail-queue-interval}) makes what was left (the
 * server stopped or was too busy). The queue is in the database, so it survives a restart and servers share it: a
 * server claims a job first, and a claim older than {@link #CLAIM_FOR} (the server stopped) is taken again. A picture
 * that cannot be decoded, or failed {@link #MAX_ATTEMPTS} times, is dropped and stays shown as uploaded.
 */
@Component
public class ThumbnailQueue implements StatusGauge {

    static final Duration CLAIM_FOR = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 3;
    /** A job this old did not get its copies right after the upload. */
    private static final Duration LATE = Duration.ofMinutes(1);
    private static final int BATCH = 20;
    private static final Logger log = LoggerFactory.getLogger(ThumbnailQueue.class);

    private record Picture(String kind, Long fileId) {
    }

    private final ThumbnailJobRepository jobs;
    private final AttachmentStore store;
    private final ThumbnailSlots slots;
    private final Map<String, ThumbnailTarget> targets;
    private final TransactionTemplate transaction;
    private final Duration wait;
    private final ExecutorService workers = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("thumbnail-", 0).factory());
    /** Pictures uploaded to this server whose copies are not made yet. */
    private final Map<Picture, CompletableFuture<Void>> making = new ConcurrentHashMap<>();

    public ThumbnailQueue(ThumbnailJobRepository jobs, AttachmentStore store, ThumbnailSlots slots,
                          List<ThumbnailTarget> targets, TransactionTemplate transaction,
                          @Value("${javaboard.attachment.thumbnail-wait:5s}") Duration wait) {
        this.jobs = jobs;
        this.store = store;
        this.slots = slots;
        this.targets = targets.stream().collect(Collectors.toUnmodifiableMap(ThumbnailTarget::kind, Function.identity()));
        this.transaction = transaction;
        this.wait = wait;
    }

    /** Queues a just saved picture's smaller copies, if it needs any (in the saving transaction). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void later(String kind, Long fileId, StoredFile file, int maxWidth) {
        if (!store.wantsCopies(file, maxWidth)) {
            return;
        }
        jobs.save(new ThumbnailJob(kind, fileId, maxWidth));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                start(new Picture(kind, fileId));
            }
        });
    }

    /** One more worker for a picture just saved; it also takes older jobs. */
    private void start(Picture picture) {
        var made = new CompletableFuture<Void>();
        making.put(picture, made);
        // Forgotten in any case: another server may have taken the job.
        made.completeOnTimeout(null, LATE.toSeconds(), TimeUnit.SECONDS).whenComplete((done, error) -> making.remove(picture));
        try {
            workers.execute(() -> {
                while (slots.run(this::makeNext).orElse(false)) {
                    // makes one picture's copies each time
                }
            });
        } catch (RejectedExecutionException stopping) {
            log.debug("The server is stopping; the copies are made after the next start");
        }
    }

    /**
     * Waits (at most {@code javaboard.attachment.thumbnail-wait}) while this server is still making the picture's
     * copies. Call it before opening a transaction, so that waiting holds no database connection.
     */
    public void await(String kind, Long fileId) {
        var made = making.get(new Picture(kind, fileId));
        if (made == null) {
            return;
        }
        try {
            made.get(wait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException late) {
            log.debug("A picture is shown as uploaded: its copies are not ready yet");
        }
    }

    @JobLabel("미뤄 둔 사진 사본 만들기")
    @Scheduled(fixedDelayString = "${javaboard.attachment.thumbnail-queue-interval:30s}")
    public void work() {
        while (Boolean.TRUE.equals(slots.tryRun(this::makeNext).value())) {
            // makes one picture's copies each time, while a slot is free
        }
    }

    /** On shutdown the pictures being made are finished; the rest waits in the database. */
    @PreDestroy
    void stop() throws InterruptedException {
        workers.shutdown();
        if (!workers.awaitTermination(10, TimeUnit.SECONDS)) {
            workers.shutdownNow();
        }
    }

    /** Makes the copies of the oldest picture no other worker or server has; false when there is none. */
    private boolean makeNext() {
        while (!workers.isShutdown()) {
            var waiting = jobs.findWaiting(Instant.now().minus(CLAIM_FOR), Limit.of(BATCH));
            if (waiting.isEmpty()) {
                return false;
            }
            for (var job : waiting) {
                var now = Instant.now();
                Integer claimed = transaction.execute(status -> jobs.claim(job.getId(), now, now.minus(CLAIM_FOR)));
                if (claimed != null && claimed > 0) {
                    make(job);
                    return true;
                }
            }
        }
        return false;
    }

    private void make(ThumbnailJob job) {
        try {
            var target = targets.get(job.getKind());
            var file = target == null ? null : target.file(job.getFileId()).orElse(null);
            if (file == null || job.getAttempts() + 1 > MAX_ATTEMPTS || !store.wantsCopies(file, job.getMaxWidth())) {
                finish(job);
                return;
            }
            var copies = store.makeCopies(file, job.getMaxWidth());
            if (copies.isEmpty()) {
                log.warn("Could not make the smaller copies of a {} picture {}; it stays shown as uploaded",
                        job.getKind(), job.getFileId());
            }
            var thumbnail = copies.map(AttachmentStore.Copies::thumbnailName).orElse(null);
            transaction.executeWithoutResult(status -> {
                jobs.deleteById(job.getId());
                if (thumbnail != null) {
                    target.attach(job.getFileId(), thumbnail);
                }
            });
            if (target.file(job.getFileId()).isEmpty()) {
                // The post was deleted meanwhile, and its files with it: these came after.
                LocalFiles.delete(store.paths(file.storedName(), thumbnail));
            }
        } finally {
            var made = making.get(new Picture(job.getKind(), job.getFileId()));
            if (made != null) {
                made.complete(null);
            }
        }
    }

    private void finish(ThumbnailJob job) {
        transaction.executeWithoutResult(status -> jobs.deleteById(job.getId()));
    }

    @Override
    public List<Reading> readings() {
        long waiting = jobs.countByCreatedAtBefore(Instant.now().minus(LATE));
        return List.of(new Reading("미뤄 둔 사진 사본", waiting + "개",
                "올린 지 1분이 지나도 못 만든 작은 사본. 서버가 한가할 때 만듭니다", waiting > 0));
    }
}
