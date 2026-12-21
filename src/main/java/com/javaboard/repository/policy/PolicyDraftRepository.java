package com.javaboard.repository.policy;

import com.javaboard.domain.policy.PolicyDraft;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyDraftRepository extends JpaRepository<PolicyDraft, String> {
}
