package com.javaboard.repository.collection;

import com.javaboard.domain.collection.SiteCollectionManager;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SiteCollectionManagerRepository extends JpaRepository<SiteCollectionManager, Long> {

    boolean existsByUserId(Long userId);

    List<SiteCollectionManager> findAllByOrderById();

    @Modifying
    @Query("delete from SiteCollectionManager m where m.userId = :userId")
    int removeUser(Long userId);
}
