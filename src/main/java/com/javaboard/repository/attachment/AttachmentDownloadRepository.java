package com.javaboard.repository.attachment;

import com.javaboard.domain.attachment.AttachmentDownload;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface AttachmentDownloadRepository extends JpaRepository<AttachmentDownload, Long> {

    Page<AttachmentDownload> findAllByOrderByCreatedAtDescIdDesc(Pageable page);

    Page<AttachmentDownload> findByBoardIdOrderByCreatedAtDescIdDesc(Long boardId, Pageable page);

    /** Whether the member took this file since {@code since} (a later part of the same download is not a new one). */
    boolean existsByAttachmentIdAndUserIdAndCreatedAtGreaterThanEqual(Long attachmentId, Long userId, Instant since);

    /** The same for a visitor (no member) from one address. */
    boolean existsByAttachmentIdAndUserIdIsNullAndIpAddressAndCreatedAtGreaterThanEqual(Long attachmentId, String ipAddress,
                                                                                         Instant since);

    /** A member's downloads and originals since {@code since}. */
    @Query("select new com.javaboard.repository.attachment.DownloadTotals(count(d), coalesce(sum(a.fileSize), 0L)) "
            + "from AttachmentDownload d left join ArticleAttachment a on a.id = d.attachmentId "
            + "where d.userId = :userId and d.createdAt >= :since")
    DownloadTotals totalsOfMember(@Param("userId") Long userId, @Param("since") Instant since);

    /** A visitor's (no member) downloads and originals from one address since {@code since}. */
    @Query("select new com.javaboard.repository.attachment.DownloadTotals(count(d), coalesce(sum(a.fileSize), 0L)) "
            + "from AttachmentDownload d left join ArticleAttachment a on a.id = d.attachmentId "
            + "where d.userId is null and d.ipAddress = :ip and d.createdAt >= :since")
    DownloadTotals totalsOfVisitor(@Param("ip") String ip, @Param("since") Instant since);
}
