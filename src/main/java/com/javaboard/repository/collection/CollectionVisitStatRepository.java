package com.javaboard.repository.collection;

import com.javaboard.domain.collection.CollectionVisitStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface CollectionVisitStatRepository extends JpaRepository<CollectionVisitStat, Long> {

    /** A day's people. */
    record Day(LocalDate day, Long visits) {
    }

    /** What was counted over some days, and the last of them. */
    record Sum(CollectionVisitStat.Kind kind, String name, Long articleId, Long visits, LocalDate last) {
    }

    /** Adds to a counter; 0 when it has no row yet. */
    @Modifying
    @Query("update CollectionVisitStat s set s.visits = s.visits + :visits where s.collectionId = :collectionId "
            + "and s.statDate = :day and s.kind = :kind and s.articleId = :articleId and s.name = :name")
    int add(Long collectionId, LocalDate day, CollectionVisitStat.Kind kind, Long articleId, String name, long visits);

    @Query("select new com.javaboard.repository.collection.CollectionVisitStatRepository$Day(s.statDate, s.visits) "
            + "from CollectionVisitStat s where s.collectionId = :collectionId and s.statDate >= :from "
            + "and s.kind = com.javaboard.domain.collection.CollectionVisitStat.Kind.PEOPLE")
    List<Day> findPeopleSince(Long collectionId, LocalDate from);

    @Query("select new com.javaboard.repository.collection.CollectionVisitStatRepository$Sum(s.kind, s.name, s.articleId, "
            + "sum(s.visits), max(s.statDate)) from CollectionVisitStat s where s.collectionId = :collectionId "
            + "and s.statDate >= :from and s.kind <> com.javaboard.domain.collection.CollectionVisitStat.Kind.PEOPLE "
            + "group by s.kind, s.name, s.articleId order by sum(s.visits) desc, s.name")
    List<Sum> sumSince(Long collectionId, LocalDate from);

    @Query("select c.id from PostCollection c where c.id in :ids")
    List<Long> findCollections(Collection<Long> ids);

    @Modifying
    @Query("delete from CollectionVisitStat s where s.statDate < :day")
    int deleteBefore(LocalDate day);

    @Modifying
    @Query("delete from CollectionVisitStat s where s.articleId = :articleId")
    int removeArticle(Long articleId);

    /** A moved post keeps its numbers. */
    @Modifying
    @Query("update CollectionVisitStat s set s.articleId = :movedId where s.articleId = :articleId")
    int follow(Long articleId, Long movedId);
}
