package com.javaboard.service.adcheck;

import com.javaboard.domain.report.ReportTarget;

import java.util.List;
import java.util.Optional;

/** One kind of thing an AI looks at for advertisements: posts, comments. Called in the caller's transaction. */
interface AdSource {

    ReportTarget target();

    /** What the AI is asked about; empty when it is gone or not to be looked at. */
    Optional<Asked> read(Long id);

    /** {@link #read} again as it is now, locked until the transaction ends so that no edit comes in between. */
    Optional<Asked> lock(Long id, Asked before);

    void report(Long id, AdVerdict found, boolean close);

    /** @param photos the photos that go with the words, first to last */
    record Asked(Long boardId, Long articleId, PostToCheck words, List<PhotosToCheck.Photo> photos) {

        /** Whether its author has changed nothing since. */
        boolean same(Asked other) {
            return words.sameWords(other.words) && photos.equals(other.photos);
        }
    }
}
