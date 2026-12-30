package com.javaboard.repository.answer;

import com.javaboard.domain.answer.AnswerBoard;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerBoardRepository extends JpaRepository<AnswerBoard, Long> {
}
