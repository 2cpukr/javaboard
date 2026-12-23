package com.javaboard.repository.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionOldAddress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PostCollectionOldAddressRepository extends JpaRepository<PostCollectionOldAddress, Long> {

    boolean existsByAddress(String address);

    /** The collection that had this address before. */
    @Query("select c from PostCollection c join PostCollectionOldAddress o on o.collectionId = c.id where o.address = :address")
    Optional<PostCollection> findCollection(String address);

    @Query("select o.address from PostCollectionOldAddress o where o.collectionId = :collectionId order by o.id")
    List<String> findAddresses(Long collectionId);
}
