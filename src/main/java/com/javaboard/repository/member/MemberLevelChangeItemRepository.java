package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberLevelChangeItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberLevelChangeItemRepository extends JpaRepository<MemberLevelChangeItem, Long> {

    List<MemberLevelChangeItem> findAllByOrderByIdAsc();
}
