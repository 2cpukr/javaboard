package com.javaboard.service.market;

import com.javaboard.domain.board.MarketDeletedSales;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's numbers of deleted 중고장터 posts go. */
@Component
public class MarketSalesMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public MarketSalesMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(MarketDeletedSales.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from MarketDeletedSales d where d.userId = :id");
    }
}
