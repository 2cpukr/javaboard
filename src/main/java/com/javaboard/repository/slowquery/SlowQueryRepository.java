package com.javaboard.repository.slowquery;

import com.javaboard.domain.slowquery.SlowQuery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SlowQueryRepository extends JpaRepository<SlowQuery, Long>, JpaSpecificationExecutor<SlowQuery> {
}
