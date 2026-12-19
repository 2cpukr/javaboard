package com.javaboard.repository.emergency;

import com.javaboard.domain.emergency.TelegramRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TelegramRecipientRepository extends JpaRepository<TelegramRecipient, Long> {

    List<TelegramRecipient> findAllByOrderByIdAsc();

    boolean existsByChatIdAndIdNot(String chatId, Long id);

    boolean existsByChatId(String chatId);
}
