package com.javaboard.repository.emergency;

import com.javaboard.domain.emergency.EmergencyRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmergencyRecipientRepository extends JpaRepository<EmergencyRecipient, Long> {

    List<EmergencyRecipient> findAllByOrderByIdAsc();

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByEmail(String email);
}
