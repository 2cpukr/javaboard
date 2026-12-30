package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** How many posts a member put up on a 중고장터 board and deleted (V200): only the numbers, nothing of the posts. */
@Entity
@Table(name = "market_deleted_sales", uniqueConstraints =
        @UniqueConstraint(name = "uk_market_deleted_sales_user_board", columnNames = {"user_id", "board_id"}))
public class MarketDeletedSales {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(nullable = false)
    private Long posted;

    @Column(nullable = false)
    private Long sold;

    @Column(nullable = false)
    private Long unsold;

    protected MarketDeletedSales() {
    }

    public MarketDeletedSales(Long userId, Long boardId, long posted, long sold, long unsold) {
        this.userId = userId;
        this.boardId = boardId;
        this.posted = posted;
        this.sold = sold;
        this.unsold = unsold;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getBoardId() { return boardId; }
    public long getPosted() { return posted; }
    public long getSold() { return sold; }
    public long getUnsold() { return unsold; }
}
