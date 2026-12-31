package com.javaboard.service.attacklog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.dto.attacklog.AttackView;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attacklog.AttackKindTotal;
import com.javaboard.repository.attacklog.AttackLogRepository;
import com.javaboard.repository.attacklog.AttackTotal;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * "공격 시도" for administrators (menu {@value #MENU}): over a period of days, the client addresses whose requests looked
 * like attacks, the latest first, with what each tried and how often. A page costs a fixed number of queries.
 */
@Service
public class AttackLogQueryService {

    public static final String MENU = "attack-logs";
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final AttackLogRepository attacks;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;
    private final AdminListSettings listSettings;
    private final BlockedAddresses blockedAddresses;
    private final StorageTimeZone storageTimeZone;

    public AttackLogQueryService(AttackLogRepository attacks, DisplayTime displayTime, OpenedPersonal opened,
                                 AdminListSettings listSettings, BlockedAddresses blockedAddresses,
                                 StorageTimeZone storageTimeZone) {
        this.attacks = attacks;
        this.displayTime = displayTime;
        this.opened = opened;
        this.listSettings = listSettings;
        this.blockedAddresses = blockedAddresses;
        this.storageTimeZone = storageTimeZone;
    }

    /** The period asked for, as {@link DateRange#of}: the last {@value #DEFAULT_DAYS} days unless given. */
    public DateRange period(LocalDate from, LocalDate to) {
        return DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
    }

    /** The address of row {@code same}, to narrow the list to; {@code null} for no row, 404 when it does not exist. */
    @Transactional(readOnly = true)
    public String addressOf(Long same) {
        return same == null ? null : personal(same).map(LogPersonal::ip)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    /** An address as the screen shows it, masked unless this administrator opened it. */
    public String shown(String address) {
        return opened.ip(address);
    }

    /** The whole address of row {@code id}; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return attacks.findById(id).map(row -> LogPersonal.named(null, null, row.getIpAddress()));
    }

    /** One page (1-based) of the client addresses in the period, their days added up; one unless {@code address} is null. */
    @Transactional(readOnly = true)
    public Page<AttackView> addresses(DateRange period, String address, int page) {
        var totals = attacks.findTotals(period.from(), period.to(), address,
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        if (totals.isEmpty()) {
            return totals.map(total -> null);
        }
        var kinds = attacks.findKinds(totals.map(AttackTotal::ipAddress).toList(), period.from(), period.to());
        var newest = attacks.findAllById(kinds.stream().map(AttackKindTotal::newestId).toList()).stream()
                .collect(Collectors.toMap(AttackLog::getId, Function.identity()));
        var ofAddress = kinds.stream().collect(Collectors.groupingBy(AttackKindTotal::ipAddress));
        return totals.map(total -> {
            var tried = ofAddress.get(total.ipAddress());
            var last = tried.stream().map(kind -> newest.get(kind.newestId()))
                    .max(Comparator.comparing(AttackLog::getLastSeenAt)).orElseThrow();
            return new AttackView(total.newestId(), opened.ip(total.ipAddress()), total.hits(), tried.stream()
                    .map(kind -> new AttackView.Tried(newest.get(kind.newestId()).getKind().label(), kind.hits(),
                            newest.get(kind.newestId()).getLastRequest())).toList(),
                    last.getUserAgent(), displayTime.format(total.firstSeenAt()), displayTime.format(total.lastSeenAt()),
                    blockedAddresses.isBlocked(total.ipAddress()));
        });
    }
}
