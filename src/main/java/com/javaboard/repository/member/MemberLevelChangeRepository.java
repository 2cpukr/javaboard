package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberLevelChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberLevelChangeRepository extends JpaRepository<MemberLevelChange, Long> {

    Optional<MemberLevelChange> findFirstByOrderByIdDesc();
}
