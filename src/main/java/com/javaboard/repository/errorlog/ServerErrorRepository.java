package com.javaboard.repository.errorlog;

import com.javaboard.domain.errorlog.ServerError;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface ServerErrorRepository extends JpaRepository<ServerError, Long> {

    /** One page of the server errors from {@code from} until {@code to}, newest first, without their stack traces (often several KB each);
     *  only those of {@code ip} unless it is null. */
    @Query(value = "select new com.javaboard.repository.errorlog.ServerErrorSummary(e.id, e.createdAt, e.status, "
            + "e.method, e.path, e.exceptionType, e.message, e.userId, e.ipAddress, e.userAgent, "
            + "case when e.stackTrace is null then false else true end) "
            + "from ServerError e where e.createdAt >= :from and e.createdAt < :to "
            + "and (cast(:ip as string) is null or e.ipAddress = :ip) order by e.createdAt desc, e.id desc",
            countQuery = "select count(e) from ServerError e where e.createdAt >= :from and e.createdAt < :to "
                    + "and (cast(:ip as string) is null or e.ipAddress = :ip)")
    Page<ServerErrorSummary> findSummaries(@Param("from") Instant from, @Param("to") Instant to,
                                          @Param("ip") String ipAddress, Pageable page);

    /** The stack trace of one server error, read when an administrator opens it. */
    @Query("select e.stackTrace from ServerError e where e.id = :id")
    Optional<String> findStackTrace(Long id);
}
