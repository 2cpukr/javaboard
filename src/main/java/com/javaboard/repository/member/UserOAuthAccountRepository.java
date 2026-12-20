package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.UserOAuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** SNS accounts linked to members ({@code user_oauth_accounts}); {@code provider} is the registration id, e.g. naver. */
public interface UserOAuthAccountRepository extends JpaRepository<UserOAuthAccount, Long> {

    Optional<UserOAuthAccount> findByProviderAndProviderUserId(String provider, String providerUserId);

    List<UserOAuthAccount> findAllByUser_IdOrderByConnectedAtAsc(Long userId);

    Optional<UserOAuthAccount> findByUser_IdAndProvider(Long userId, String provider);

    long countByUser_Id(Long userId);

    /**
     * Members who can sign in only with {@code provider}: active, not purged, no password, and not linked to any of
     * {@code others} (the other providers still offered; never empty).
     */
    @Query("""
            select count(distinct a.user.id) from UserOAuthAccount a
            where a.provider = :provider and a.user.status = :active and a.user.purgedAt is null
              and a.user.passwordHash is null
              and not exists (select 1 from UserOAuthAccount o where o.user = a.user and o.provider in :others)
            """)
    long countOnlyLoginWith(@Param("provider") String provider, @Param("others") Collection<String> others,
                            @Param("active") MemberStatus active);
}
