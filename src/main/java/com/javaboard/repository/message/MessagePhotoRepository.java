package com.javaboard.repository.message;

import com.javaboard.domain.message.MessagePhoto;
import com.javaboard.repository.attachment.StoredFileRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MessagePhotoRepository extends StoredFileRepository<MessagePhoto> {

    /** A sending's photos in the order they were chosen. */
    List<MessagePhoto> findByGroupIdOrderById(Long groupId);

    Optional<MessagePhoto> findByIdAndGroupId(Long id, Long groupId);

    /** The photos of these groups, locked until the transaction ends (see {@code MessagePhotos.release}). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MessagePhoto p where p.groupId in :groupIds order by p.id")
    List<MessagePhoto> lockByGroups(Collection<Long> groupIds);
}
