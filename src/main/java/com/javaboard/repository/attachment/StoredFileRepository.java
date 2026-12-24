package com.javaboard.repository.attachment;

import com.javaboard.domain.attachment.HasStoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** The repository of a table whose rows keep a file in the attachment folder. */
@NoRepositoryBean
public interface StoredFileRepository<F extends HasStoredFile> extends JpaRepository<F, Long> {

    /** Of these stored names, those a row has (the folder cleanup's check, by the unique stored name). */
    @Query("select f.storedName from #{#entityName} f where f.storedName in :names")
    List<String> findStoredNames(@Param("names") Collection<String> names);

    /** Puts a smaller copy made later on a file that has none. */
    @Modifying
    @Query("update #{#entityName} f set f.thumbnailName = :name where f.id = :id and f.thumbnailName is null")
    int attachThumbnail(@Param("id") Long id, @Param("name") String name);
}
