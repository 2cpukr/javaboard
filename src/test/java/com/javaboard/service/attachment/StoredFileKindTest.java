package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.board.CommentImage;
import com.javaboard.domain.common.ImageType;
import com.javaboard.repository.board.CommentImageRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Every table of files in the attachment folder is known to the smaller copies and to the folder cleanup. */
class StoredFileKindTest extends WebIntegrationTest {

    @Autowired
    private List<ThumbnailTarget> targets;
    @Autowired
    private List<AttachmentFolderUse> uses;
    @Autowired
    private CommentImageRepository images;
    @Autowired
    private TransactionTemplate transaction;

    @Test
    void theKindsKeepTheNamesTheirStoredJobsCarry() {
        assertThat(targets.stream().map(ThumbnailTarget::kind).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("ATTACHMENT", "COMMENT", "EDITOR", "COLLECTION", "MESSAGE", "VOTE");
        assertThat(uses).hasSize(5);
    }

    @Test
    void aKindFindsItsFilesAndPutsASmallerCopyOnlyOnce() {
        var name = "stored-file-kind-test";
        var saved = images.save(new CommentImage(new StoredFile(name, "photo.png", 10, ImageType.PNG, 2000, 1000, null)));
        var comments = targets.stream().filter(target -> target.kind().equals(ThumbnailTarget.COMMENT)).findFirst().orElseThrow();

        assertThat(((AttachmentFolderUse) comments).inUse(List.of(name, "unknown"))).containsExactly(name);
        assertThat(comments.file(saved.getId())).map(StoredFile::storedName).contains(name);
        assertThat(attach(comments, saved.getId(), name + "-t")).isTrue();
        assertThat(attach(comments, saved.getId(), "other")).isFalse();
        var found = images.findById(saved.getId()).orElseThrow();
        assertThat(found.getThumbnailName()).isEqualTo(name + "-t");
        assertThat(found.widthWithin(800)).isEqualTo(800);
        assertThat(found.heightWithin(800)).isEqualTo(400);
        images.delete(found);
    }

    private boolean attach(ThumbnailTarget target, Long id, String thumbnail) {
        return Boolean.TRUE.equals(transaction.execute(status -> target.attach(id, thumbnail)));
    }
}
