package com.javaboard.service.system;

import com.javaboard.domain.system.AdminAlert;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The admin alerts ({@link AdminAlerts}) each {@link AdminAlertPlace} lists until an administrator confirms them there
 * (audited), and how many are open, which every admin page tells those who may read that menu (layout banner; counted
 * at most every {@value #COUNT_CACHE_SECONDS} seconds).
 */
@Service
public class AdminAlertLists {

    static final long COUNT_CACHE_SECONDS = 30;
    private static final int CONFIRMED_SHOWN = 20;

    private final AdminAlertRepository alerts;
    private final AuditRecorder auditRecorder;
    private final AdminMenuAccess menus;
    private final Set<String> blockKinds;
    private volatile Counted counted;

    private record Counted(Map<AdminAlertPlace, Long> open, Instant at) {
    }

    /** How many alerts of a place wait to be confirmed. */
    public record Open(AdminAlertPlace place, long count) {
    }

    public AdminAlertLists(AdminAlertRepository alerts, AuditRecorder auditRecorder, AdminMenuAccess menus,
                           List<BlockAlertSource> blockSources) {
        this.alerts = alerts;
        this.auditRecorder = auditRecorder;
        this.menus = menus;
        this.blockKinds = blockSources.stream().flatMap(source -> source.blockAlertKinds().stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    private AdminAlertPlace placeOf(String kind) {
        return blockKinds.contains(kind) ? AdminAlertPlace.BLOCKS : AdminAlertPlace.SYSTEM;
    }

    /** The places with alerts to confirm that the signed-in administrator may open; none when it cannot be read. */
    public List<Open> openPlaces() {
        var open = openCounts();
        return Arrays.stream(AdminAlertPlace.values())
                .filter(place -> open.getOrDefault(place, 0L) > 0 && menus.canRead(place.menu()))
                .map(place -> new Open(place, open.get(place))).toList();
    }

    private Map<AdminAlertPlace, Long> openCounts() {
        var now = Instant.now();
        var kept = counted;
        if (kept != null && Duration.between(kept.at(), now).getSeconds() < COUNT_CACHE_SECONDS) {
            return kept.open();
        }
        try {
            var open = new EnumMap<AdminAlertPlace, Long>(AdminAlertPlace.class);
            alerts.countOpenByKind().forEach(count -> open.merge(placeOf(count.getKind()), count.getAlerts(), Long::sum));
            counted = new Counted(open, now);
            return open;
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    @EventListener
    public void onRaised(AdminAlertRaised raised) {
        counted = null;
    }

    @Transactional(readOnly = true)
    public List<AdminAlert> open(AdminAlertPlace place) {
        return alerts.findByConfirmedAtIsNullOrderByLastAtDesc().stream()
                .filter(alert -> placeOf(alert.getKind()) == place).toList();
    }

    /** The latest confirmed alerts of the place, for the record. */
    @Transactional(readOnly = true)
    public List<AdminAlert> confirmed(AdminAlertPlace place) {
        var latest = PageRequest.of(0, CONFIRMED_SHOWN);
        return place == AdminAlertPlace.BLOCKS
                ? alerts.findByConfirmedAtIsNotNullAndKindInOrderByConfirmedAtDesc(blockKinds, latest)
                : alerts.findByConfirmedAtIsNotNullAndKindNotInOrderByConfirmedAtDesc(blockKinds, latest);
    }

    /** An administrator has seen the alert (and dealt with it); 404 when the place has no such open one. */
    @Transactional
    public void confirm(AdminAlertPlace place, Long id) {
        var alert = alerts.findById(id)
                .filter(found -> found.getConfirmedAt() == null && placeOf(found.getKind()) == place)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "확인할 알림이 없습니다."));
        alert.confirm(Instant.now());
        auditRecorder.recordAdminAction(place.confirmed(), String.valueOf(id), "kind=" + alert.getKind());
        counted = null;
    }
}
