package com.javaboard.service.address;

import com.javaboard.service.address.AddressTrail.Seen;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adds up the rows one address left in a record table, for its {@link AddressTrail}. The entity has {@code id},
 * {@code ipAddress} and {@code createdAt}, with an index on the last two so only the address's rows are read. The other
 * attributes are named by the calling code, never by a request.
 */
@Component
public class AddressRows {

    /** Members told apart; the screen says how many there are, not who. */
    private static final int MAX_MEMBERS = 1_000;

    /** How many rows, when, and the newest one's id. */
    public record Totals(long count, Instant first, Instant last, Long newest) {
    }

    private final EntityManager entityManager;

    public AddressRows(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Totals totals(Class<?> entity, String address, Instant since) {
        return entityManager.createQuery("select new com.javaboard.service.address.AddressRows$Totals(count(r), min(r.createdAt), "
                        + "max(r.createdAt), max(r.id))" + rows(entity), Totals.class)
                .setParameter("address", address).setParameter("since", since).getSingleResult();
    }

    /** The {@code max} most frequent values of {@code attribute} with how many rows have them. */
    public List<Seen> top(Class<?> entity, String attribute, String address, Instant since, int max) {
        var value = "r." + attribute;
        return entityManager.createQuery("select new com.javaboard.service.address.AddressTrail$Seen(cast(" + value
                        + " as string), count(r))" + rows(entity) + " and " + value + " is not null group by " + value
                        + " order by count(r) desc, " + value, Seen.class)
                .setParameter("address", address).setParameter("since", since).setMaxResults(max).getResultList().stream()
                .filter(seen -> !seen.value().isBlank()).toList();
    }

    /** {@link #top} by value, for an attribute with few different ones. */
    public Map<String, Long> counts(Class<?> entity, String attribute, String address, Instant since) {
        var counts = new LinkedHashMap<String, Long>();
        top(entity, attribute, address, since, 100).forEach(seen -> counts.put(seen.value(), seen.times()));
        return counts;
    }

    /** The members of the rows; {@code attribute} is their id. */
    public Set<Long> members(Class<?> entity, String attribute, String address, Instant since) {
        return new HashSet<>(entityManager.createQuery("select distinct r." + attribute + rows(entity) + " and r." + attribute
                        + " is not null", Long.class)
                .setParameter("address", address).setParameter("since", since).setMaxResults(MAX_MEMBERS).getResultList());
    }

    /** {@link #members} of the rows that did one of {@code actions} ({@code action} attribute). */
    public Set<Long> membersWho(Class<?> entity, String attribute, Set<String> actions, String address, Instant since) {
        return new HashSet<>(entityManager.createQuery("select distinct r." + attribute + rows(entity) + " and r." + attribute
                        + " is not null and r.action in :actions", Long.class).setParameter("actions", actions)
                .setParameter("address", address).setParameter("since", since).setMaxResults(MAX_MEMBERS).getResultList());
    }

    private static String rows(Class<?> entity) {
        return " from " + entity.getSimpleName() + " r where r.ipAddress = :address and r.createdAt >= :since";
    }
}
