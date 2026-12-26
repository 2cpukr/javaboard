package com.javaboard.repository.analytics;

import com.javaboard.dto.analytics.AgentTotal;
import com.javaboard.dto.common.SearchWords;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Looks User-Agents of the daily statistics up by a part of them, however few requests they sent. */
@Repository
public class UserAgentSearch {

    /** The {@code agents} with the most requests, and how many there are in all. */
    public record Found(List<AgentTotal> agents, long count) {
    }

    private final EntityManager entityManager;

    public UserAgentSearch(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * @param text  what the User-Agent contains, ignoring case; {@code ""} for any
     * @param signs one of these too, as written; empty for any
     */
    public Found find(LocalDate from, LocalDate to, String text, List<String> signs, int max) {
        var likes = new ArrayList<String>();
        var rows = new StringBuilder(" from UserAgentDailyStat s where s.statDate between :from and :to");
        if (!text.isEmpty()) {
            likes.add(SearchWords.likePattern(text.toLowerCase(Locale.ROOT)));
            rows.append(" and lower(s.userAgent) like :like0 escape '\\'");
        }
        for (int i = 0; i < signs.size(); i++) {
            rows.append(i == 0 ? " and (" : " or ").append("s.userAgent like :like").append(likes.size()).append(" escape '\\'");
            likes.add(SearchWords.likePattern(signs.get(i)));
        }
        rows.append(signs.isEmpty() ? "" : ")");
        var agents = entityManager.createQuery("select new com.javaboard.dto.analytics.AgentTotal(max(s.id), max(s.userAgent), "
                + "sum(s.requestCount), sum(s.blockedCount))" + rows
                + " group by s.agentHash order by sum(s.requestCount) desc, max(s.userAgent)", AgentTotal.class).setMaxResults(max);
        var count = entityManager.createQuery("select count(distinct s.agentHash)" + rows, Long.class);
        for (var query : List.of(agents, count)) {
            query.setParameter("from", from).setParameter("to", to);
            for (int i = 0; i < likes.size(); i++) {
                query.setParameter("like" + i, likes.get(i));
            }
        }
        var found = agents.getResultList();
        return new Found(found, found.size() < max ? found.size() : count.getSingleResult());
    }
}
