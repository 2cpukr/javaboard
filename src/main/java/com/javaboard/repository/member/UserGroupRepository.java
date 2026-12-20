package com.javaboard.repository.member;

import com.javaboard.domain.member.UserGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface UserGroupRepository extends JpaRepository<UserGroup, Long> {

    boolean existsByCode(String code);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    List<UserGroup> findAllByOrderBySortOrderAscIdAsc();

    List<UserGroup> findAllByIsActiveTrueOrderBySortOrderAscIdAsc();

    List<UserGroup> findAllByCodeInAndIsActiveTrue(Collection<String> codes);

    List<UserGroup> findAllByCodeIn(Collection<String> codes);
}
