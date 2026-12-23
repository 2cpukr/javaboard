package com.javaboard.repository.maillog;

import com.javaboard.domain.mail.MailFailure;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

/**
 * The mail request records. Updates name the row by id and its {@code createdAt} too, so PostgreSQL looks in one
 * monthly partition only.
 */
public interface MailRequestRepository extends JpaRepository<MailRequest, Long> {

    /** The mail server took the mail. */
    @Modifying
    @Query("update MailRequest r set r.result = :sent, r.attempts = r.attempts + 1, r.updatedAt = :now "
            + "where r.id = :id and r.createdAt = :at")
    int sent(@Param("id") long id, @Param("at") Instant at, @Param("sent") MailRequestResult sent, @Param("now") Instant now);

    /** One try failed; it is tried again later. */
    @Modifying
    @Query("update MailRequest r set r.failure = :failure, r.replyCode = :code, r.attempts = r.attempts + 1, "
            + "r.updatedAt = :now where r.id = :id and r.createdAt = :at")
    int failed(@Param("id") long id, @Param("at") Instant at, @Param("failure") MailFailure failure,
               @Param("code") Integer code, @Param("now") Instant now);

    /** It will not go out; the last try's failure stays. */
    @Modifying
    @Query("update MailRequest r set r.result = :failed, r.updatedAt = :now where r.id = :id and r.createdAt = :at")
    int gaveUp(@Param("id") long id, @Param("at") Instant at, @Param("failed") MailRequestResult failed,
               @Param("now") Instant now);

    /** It will not go out, for this reason (expired, mail off): no try was made. */
    @Modifying
    @Query("update MailRequest r set r.result = :failed, r.failure = :failure, r.replyCode = null, r.updatedAt = :now "
            + "where r.id = :id and r.createdAt = :at")
    int gaveUp(@Param("id") long id, @Param("at") Instant at, @Param("failed") MailRequestResult failed,
               @Param("failure") MailFailure failure, @Param("now") Instant now);
}
