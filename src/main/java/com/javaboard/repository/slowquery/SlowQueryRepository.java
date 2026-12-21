package com.javaboard.repository.slowquery;

import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface SlowQueryRepository extends JpaRepository<SlowQuery, Long> {

    /** One page of the records of these kinds, newest first. */
    Page<SlowQuery> findByKindInOrderByCreatedAtDescIdDesc(Collection<SlowQueryKind> kinds, Pageable page);

    /** How many records each kind has: rows of {kind, count}. */
    @Query("select q.kind, count(q) from SlowQuery q group by q.kind")
    List<Object[]> countByKind();
}
