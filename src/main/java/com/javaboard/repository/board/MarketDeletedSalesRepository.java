package com.javaboard.repository.board;

import com.javaboard.domain.board.MarketDeletedSales;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface MarketDeletedSalesRepository extends JpaRepository<MarketDeletedSales, Long> {

    Optional<MarketDeletedSales> findByUserIdAndBoardId(Long userId, Long boardId);

    @Modifying
    @Query("update MarketDeletedSales d set d.posted = d.posted + 1, d.sold = d.sold + :sold, d.unsold = d.unsold + :unsold "
            + "where d.userId = :userId and d.boardId = :boardId")
    int add(Long userId, Long boardId, long sold, long unsold);
}
