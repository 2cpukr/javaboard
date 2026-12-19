package com.javaboard.repository.system;

import com.javaboard.domain.system.JobRun;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    /** The latest runs, newest first. */
    List<JobRun> findAllByOrderByStartedAtDescIdDesc(Pageable page);
}
