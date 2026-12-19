package com.javaboard.repository.system;

import com.javaboard.domain.system.JobRun;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    /** The latest runs, newest first. */
    List<JobRun> findAllByOrderByStartedAtDescIdDesc(Pageable page);

    /** A page of runs, newest first (정기 작업 결과). */
    Page<JobRun> findByOrderByStartedAtDescIdDesc(Pageable page);

    /** A page of failed runs, newest first. */
    Page<JobRun> findBySuccessFalseOrderByStartedAtDescIdDesc(Pageable page);
}
