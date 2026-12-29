package com.javaboard.service.minigame.vote;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVoteQuestion;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVotePhotoChange;
import com.javaboard.dto.minigame.vote.DailyVoteQuestionList;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteQuestionRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What administrators do with the kept questions of A vs B (admin menu 미니 게임): add, change, delete, put in order, use again. */
@Service
public class DailyVoteQuestionDesk {

    static final int MOST = 500;
    private static final String GONE = "이미 걸렸거나 없어진 질문입니다.";

    private final DailyVoteQuestionRepository questions;
    private final DailyVotePhotos photos;
    private final DailyVoteSettings settings;
    private final StorageTimeZone storageTimeZone;
    private final AuditRecorder auditRecorder;

    public DailyVoteQuestionDesk(DailyVoteQuestionRepository questions, DailyVotePhotos photos, DailyVoteSettings settings,
                                 StorageTimeZone storageTimeZone, AuditRecorder auditRecorder) {
        this.questions = questions;
        this.photos = photos;
        this.settings = settings;
        this.storageTimeZone = storageTimeZone;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public DailyVoteQuestionList list() {
        int year = LocalDate.now(storageTimeZone.zone()).getYear();
        var photoIds = new HashMap<Long, Map<VoteChoice, Long>>();
        photos.ofQuestions().forEach(photo -> photoIds.computeIfAbsent(photo.getQuestionId(), id -> new EnumMap<>(VoteChoice.class))
                .put(photo.getSide(), photo.getId()));
        return new DailyVoteQuestionList(rows(questions.findByUsedOnIsNullOrderByPositionAscIdAsc(), photoIds, year),
                rows(questions.findByUsedOnIsNotNullOrderByUsedOnDescIdDesc(), photoIds, year), settings.days(),
                DailyVoteText.MAX_LENGTH, photos.maxBytes());
    }

    private static List<DailyVoteQuestionList.Row> rows(List<DailyVoteQuestion> found, Map<Long, Map<VoteChoice, Long>> photoIds, int thisYear) {
        return found.stream().map(question -> {
            var its = photoIds.getOrDefault(question.getId(), Map.of());
            return new DailyVoteQuestionList.Row(question.getId(), question.getChoiceA(), question.getChoiceB(),
                    day(question.getUsedOn(), thisYear), its.get(VoteChoice.A), its.get(VoteChoice.B));
        }).toList();
    }

    private static String day(LocalDate day, int thisYear) {
        return day == null ? null : (day.getYear() == thisYear ? "" : day.getYear() + "년 ")
                + day.getMonthValue() + "월 " + day.getDayOfMonth() + "일";
    }

    /** It is hung next: whoever adds one has it in mind now, and may drag it further down. */
    @Transactional
    public void add(Long adminUserId, String typedA, String typedB, List<DailyVotePhotoChange> photoChanges) {
        var words = DailyVoteText.Choices.of(typedA, typedB);
        requireNew(words, null);
        if (questions.count() >= MOST) {
            throw new BusinessException(HttpStatus.CONFLICT, "질문은 " + MOST + "개까지 넣을 수 있습니다.");
        }
        var saved = questions.save(new DailyVoteQuestion(words.a(), words.b(), questions.firstPosition() - 1, null));
        photos.changeOfQuestion(saved.getId(), adminUserId, photoChanges);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_QUESTION_CREATE, String.valueOf(saved.getId()));
    }

    /** 409 when another one ({@code but}: not this one) asks the same. */
    private void requireNew(DailyVoteText.Choices words, Long but) {
        questions.findSame(words.a().toLowerCase(Locale.ROOT), words.b().toLowerCase(Locale.ROOT)).stream()
                .filter(same -> !same.getId().equals(but)).findFirst().ifPresent(same -> {
                    throw new BusinessException(HttpStatus.CONFLICT, same.getUsedOn() == null ? "같은 질문이 이미 있습니다."
                            : "이미 쓴 질문에 있습니다. 거기서 \"다시 넣기\"를 눌러 주세요.");
                });
    }

    /**
     * Changes the words and the photos of one that waits. {@code seenA} and {@code seenB}: what it said when the form was
     * opened, so that an older tab does not put back what another administrator changed.
     */
    @Transactional
    public void edit(Long adminUserId, Long id, String seenA, String seenB, String typedA, String typedB,
                     List<DailyVotePhotoChange> photoChanges) {
        var words = DailyVoteText.Choices.of(typedA, typedB);
        requireNew(words, id);
        if (questions.reword(id, words.a(), words.b(), seenA, seenB) == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 걸렸거나 다른 곳에서 바뀐 질문입니다. 새로고침한 뒤 다시 고쳐 주세요.");
        }
        photos.changeOfQuestion(id, adminUserId, photoChanges);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_QUESTION_UPDATE, String.valueOf(id));
    }

    /** One always stays, waiting or used, so that there is something to hang. */
    @Transactional
    public void delete(Long id) {
        if (questions.count() == 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "질문이 하나는 있어야 합니다. 다른 질문을 넣은 뒤 지워 주세요.");
        }
        require(questions.deleteWaiting(id));
        photos.deleteOfQuestion(id);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_QUESTION_DELETE, String.valueOf(id));
    }

    /** Puts it in front of another one that waits, or last without one. */
    @Transactional
    public void move(Long id, Long before) {
        var order = new ArrayList<>(questions.waitingIds());
        require(order.remove(id) ? 1 : 0);
        int at = before == null ? order.size() : order.indexOf(before);
        require(at < 0 ? 0 : 1);
        order.add(at, id);
        for (int i = 0; i < order.size(); i++) {
            questions.place(order.get(i), i + 1);
        }
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_QUESTION_MOVE, String.valueOf(id));
    }

    /** It waits again, after the others. */
    @Transactional
    public void useAgain(Long id) {
        require(questions.useAgain(id, questions.lastPosition() + 1));
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_QUESTION_REUSE, String.valueOf(id));
    }

    private static void require(int changed) {
        if (changed == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, GONE);
        }
    }
}
