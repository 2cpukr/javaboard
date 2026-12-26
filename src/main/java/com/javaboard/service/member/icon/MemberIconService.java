package com.javaboard.service.member.icon;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.level.LevelIconStore;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

/**
 * Nickname icons (마이페이지 > 닉네임 아이콘), used only while administrators switch them on
 * ({@link MemberIconSettings}). An upload is a PNG, JPEG, GIF or WebP up to {@link MemberIconSettings#maxBytes()}, so a
 * phone's photo as it is; the site redraws it as a PNG exactly twice the shown height and at most twice the widest width (a short, wide picture is
 * centred on a transparent band); pages show it with a "2x" srcset, at half its pixels, so it is the set height and
 * never wider than allowed. A changed size applies to icons uploaded afterwards. The
 * redraw also drops whatever the file carried besides the picture (location, comments). Files are kept with the level
 * icons ({@link LevelIconStore}, a new name each time, so browsers may keep them); the old file goes once the change
 * commits. The name is on {@code user_profiles.icon_file}, read with the author's name.
 */
@Service
public class MemberIconService {

    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    private final UserProfileRepository profiles;
    private final MemberLookup members;
    private final MemberIconSettings settings;
    private final LevelIconStore store;
    private final AuditRecorder auditRecorder;
    private final TransactionTemplate transactions;

    public MemberIconService(UserProfileRepository profiles, MemberLookup members, MemberIconSettings settings,
                             LevelIconStore store, AuditRecorder auditRecorder, TransactionTemplate transactions) {
        this.profiles = profiles;
        this.members = members;
        this.settings = settings;
        this.store = store;
        this.auditRecorder = auditRecorder;
        this.transactions = transactions;
    }

    public boolean enabled() {
        return settings.enabled();
    }

    /** Where the member's icon is shown from, {@code null} for none. */
    @Transactional(readOnly = true)
    public String url(Long userId) {
        return profiles.findIconFile(userId).map(store::urlOf).orElse(null);
    }

    /**
     * Replaces the member's icon with the uploaded picture (400 on field {@code file} when it is not one we take). It is
     * drawn before the transaction, which would hold a database connection meanwhile.
     */
    public void upload(Long userId, MultipartFile file) {
        requireEnabled();
        byte[] png = redraw(file);
        transactions.executeWithoutResult(status -> replace(userId, png));
    }

    private void replace(Long userId, byte[] png) {
        var user = members.requireActive(userId);
        var old = profiles.findIconFile(userId).orElse(null);
        profiles.changeIconFile(userId, store.store(png, ImageType.PNG));
        store.deleteAfterCommit(old);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_ICON_UPDATE, user);
    }

    /** Takes the member's icon away (nothing when they have none). */
    @Transactional
    public void remove(Long userId) {
        requireEnabled();
        var user = members.requireActive(userId);
        if (clear(userId)) {
            auditRecorder.recordMemberAction(AuditAction.MEMBER_ICON_UPDATE, user, "removed");
        }
    }

    /**
     * Takes the member's icon away whether or not icons are switched on, without auditing (the caller does): an
     * administrator clearing an unsuitable icon. Whether there was one.
     */
    @Transactional
    public boolean clear(Long userId) {
        var old = profiles.findIconFile(userId);
        if (old.isEmpty()) {
            return false;
        }
        profiles.changeIconFile(userId, null);
        store.deleteAfterCommit(old.get());
        return true;
    }

    /** The member's icon file goes once their purge commits ({@code MemberAccountDataCleaner}, before the row goes). */
    public void forget(Long userId) {
        profiles.findIconFile(userId).ifPresent(store::deleteAfterCommit);
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "닉네임 아이콘을 사용하지 않습니다.");
        }
    }

    /** The picture fitted into twice the shown size, on a band exactly twice the shown height, as a PNG. */
    private byte[] redraw(MultipartFile file) {
        int boxWidth = settings.maxWidth() * 2;
        int boxHeight = settings.height() * 2;
        var picture = UploadedPicture.read(file, "아이콘", settings.maxBytes(), ACCEPTED, boxWidth, boxHeight);
        return UploadedPicture.png(UploadedPicture.fit(picture, boxWidth, boxHeight, 0, boxHeight));
    }
}
