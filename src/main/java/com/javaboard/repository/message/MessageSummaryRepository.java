package com.javaboard.repository.message;

import com.javaboard.domain.message.MessageSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Messages as the boxes list them ({@link MessageSummary}, without their text). A search that looks at the text
 * matches on {@code Message} and lists the matching ids here ({@code MatchingIds}).
 */
public interface MessageSummaryRepository extends JpaRepository<MessageSummary, Long>,
        JpaSpecificationExecutor<MessageSummary> {
}
