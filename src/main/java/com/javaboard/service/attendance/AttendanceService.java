package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.RpsHand;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Attending (once a day per account, administrators like members, storage time zone) and deleting a greeting. The arrival rank is the day's count
 * so far plus one (deleted greetings keep their slot); two members arriving together collide on the unique rank and
 * the later one simply tries again. Days in a row continue from yesterday's attendance unless its greeting was
 * deleted. A member deleting their greeting loses all its points (the balance may go negative); an administrator's
 * deletion leaves them, as on boards. Either way the day stays used.
 */
@Service
public class AttendanceService {

    public static final String OFF = "출석체크를 쓰지 않습니다.";
    public static final String ALREADY = "오늘은 이미 출석했습니다.";
    public static final String BUSY = "출석하는 사람이 많습니다. 다시 시도하세요.";
    public static final String NOT_FOUND = "덕담을 찾을 수 없습니다.";
    private static final int ATTEMPTS = 5;

    private final AttendanceRules rules;
    private final AttendanceSettings settings;
    private final AttendanceCheckRepository checks;
    private final EntityManager entityManager;
    private final PointLedger ledger;
    private final AuditRecorder auditRecorder;
    private final StorageTimeZone storageTimeZone;
    private final TransactionTemplate transactions;
    private final AttendanceRpsRules rpsRules;
    private final AttendanceLimits limits;

    public AttendanceService(AttendanceRules rules, AttendanceSettings settings, AttendanceCheckRepository checks,
                             EntityManager entityManager, PointLedger ledger, AuditRecorder auditRecorder,
                             StorageTimeZone storageTimeZone, TransactionTemplate transactions,
                             AttendanceRpsRules rpsRules, AttendanceLimits limits) {
        this.rules = rules;
        this.settings = settings;
        this.checks = checks;
        this.entityManager = entityManager;
        this.ledger = ledger;
        this.auditRecorder = auditRecorder;
        this.storageTimeZone = storageTimeZone;
        this.transactions = transactions;
        this.rpsRules = rpsRules;
        this.limits = limits;
    }

    /** Today's date in the storage time zone, which decides what "once a day" and "in a row" mean. */
    public LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /**
     * Records today's attendance with its points: a greeting, or with rock-paper-scissors on a hand ({@code hand}) and
     * a phrase. {@code address} is the member's address for one attendance per address a day (only its day's hash is
     * kept). 409 when the member, or the address, already attended today or outside the attendance hours.
     */
    public AttendanceCheck attend(Long userId, String input, String hand, String address) {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, OFF);
        }
        rules.requirePointsOn();
        limits.requireOpen();
        boolean rps = rpsRules.on();
        var played = rps ? rpsRules.hand(hand) : null;
        var text = rps ? rpsRules.phrase(input) : rules.greeting(input);
        var today = today();
        var addressHash = limits.addressHash(address, today);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                return transactions.execute(status -> insert(userId, today, text, played, addressHash));
            } catch (DataIntegrityViolationException collision) {
                if (checks.findByUser_IdAndCheckDate(userId, today).isPresent()) {
                    throw new BusinessException(HttpStatus.CONFLICT, ALREADY);
                }
                if (addressHash != null && checks.existsByCheckDateAndIpHash(today, addressHash)) {
                    throw new BusinessException(HttpStatus.CONFLICT, AttendanceLimits.SAME_ADDRESS);
                }
            }
        }
        throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, BUSY);
    }

    private AttendanceCheck insert(Long userId, LocalDate today, String text, RpsHand hand, String addressHash) {
        if (checks.findByUser_IdAndCheckDate(userId, today).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, ALREADY);
        }
        if (addressHash != null && checks.existsByCheckDateAndIpHash(today, addressHash)) {
            throw new BusinessException(HttpStatus.CONFLICT, AttendanceLimits.SAME_ADDRESS);
        }
        int rank = Math.toIntExact(checks.countByCheckDate(today) + 1);
        var yesterday = checks.findByUser_IdAndCheckDate(userId, today.minusDays(1)).orElse(null);
        AttendanceCheck check;
        if (hand == null) {
            int daysInRow = yesterday == null || yesterday.isDeleted() ? 1 : yesterday.getStreakDays() + 1;
            check = new AttendanceCheck(entityManager.getReference(User.class, userId), today, text,
                    rules.draw(text, rank, daysInRow));
        } else {
            var play = rpsRules.play(hand, text, rank, yesterday);
            check = new AttendanceCheck(entityManager.getReference(User.class, userId), today, text, play.points());
            check.played(hand, play.server());
        }
        check.fromAddress(addressHash);
        check = checks.saveAndFlush(check);
        ledger.apply(PointChange.once(userId, check.getPoints(), PointReason.ATTENDANCE, String.valueOf(check.getId()), null));
        return check;
    }

    /** The member deletes their own greeting; its points are taken back. */
    @Transactional
    public void deleteOwn(Long userId, Long id) {
        var check = checks.findById(id).filter(found -> found.getUser().getId().equals(userId) && !found.isDeleted())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        check.delete(Instant.now());
        ledger.takeBack(userId, PointReason.ATTENDANCE, String.valueOf(id), null);
        auditRecorder.recordMemberAction(AuditAction.ATTENDANCE_DELETE, check.getUser(), "id=" + id);
    }

    /** An administrator deletes a greeting; the member keeps its points. */
    @Transactional
    public void deleteByAdministrator(Long id) {
        var check = checks.findById(id).filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        check.delete(Instant.now());
        auditRecorder.recordAdminAction(AuditAction.ATTENDANCE_ADMIN_DELETE, String.valueOf(id));
    }
}
