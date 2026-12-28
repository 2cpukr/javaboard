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
 * phone's photo as it is; the site redraws it as a PNG exactly twice the shown height and at most twice the widest width (a wide
 * one is drawn lower, {@link MemberIconSettings#drawnHeight}, centred on a transparent band); pages show it with a "2x" srcset, at half its pixels, so it is the set height and
 * never wider than allowed. A second file beside it ({@link LevelIconStore#nameBeside}) keeps the picture large enough for
 * the profile card and 내 정보 ({@link #largeUrl}). A changed size applies to icons uploaded afterwards. The
 * redraw also drops whatever the file carried besides the picture (location, comments). Files are kept with the level
 * icons ({@link LevelIconStore}, a new name each time, so browsers may keep them); the old file goes once the change
 * commits. The name is on {@code user_profiles.icon_file}, read with the author's name.
 */
@Service
public class MemberIconService {

    /** What a member without icons is told ({@link #ban}). */
    public static final String BANNED = "관리자가 아이콘 사용을 막았습니다.";

    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    /** The large picture: twice the largest it is shown at (내 정보, my-page.css {@code .my-face}). */
    private static final int LARGE_WIDTH = 240;
    private static final int LARGE_HEIGHT = 120;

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
     * Where the large picture of an icon file is shown from, instead of the first letter of the nickname; the small one for
     * an icon uploaded before large ones were kept, {@code null} for none or while icons are off.
     */
    public String largeUrl(String iconFile) {
        if (iconFile == null || !settings.enabled()) {
            return null;
        }
        var large = LevelIconStore.nameBeside(iconFile);
        return store.urlOf(store.exists(large) ? large : iconFile);
    }

    /** The same for an icon known by where its small picture is shown from ({@code MemberDisplayNames.Author.icon}). */
    public String largeUrlOf(String url) {
        return url == null ? null : largeUrl(url.substring(LevelIconStore.URL_PREFIX.length()));
    }

    /**
     * Replaces the member's icon with the uploaded picture (400 on field {@code file} when it is not one we take). It is
     * drawn before the transaction, which would hold a database connection meanwhile.
     */
    public void upload(Long userId, MultipartFile file) {
        requireEnabled();
        if (banned(userId)) {
            throw refused();
        }
        var pictures = redraw(file);
        transactions.executeWithoutResult(status -> replace(userId, pictures));
    }

    private void replace(Long userId, Pictures pictures) {
        var user = members.requireActive(userId);
        var old = profiles.findIconFile(userId).orElse(null);
        var name = store.store(pictures.small(), ImageType.PNG);
        store.storeBeside(name, pictures.large());
        // Asked again as it is written: an administrator may have banned the member while the picture was drawn.
        if (profiles.putIconFile(userId, name) == 0) {
            store.delete(name);
            store.delete(LevelIconStore.nameBeside(name));
            throw refused();
        }
        deleteAfterCommit(old);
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
        deleteAfterCommit(old.get());
        return true;
    }

    /** Whether an administrator took icons away from the member: they have none and may not upload one. */
    @Transactional(readOnly = true)
    public boolean banned(Long userId) {
        return profiles.isIconBanned(userId);
    }

    /**
     * Takes icons away from the member, the present one too, or lets them upload one again; without auditing, like
     * {@link #clear}. Whether anything changed.
     */
    @Transactional
    public boolean ban(Long userId, boolean banned) {
        if (profiles.banIcon(userId, banned) == 0) {
            return false;
        }
        if (banned) {
            clear(userId);
        }
        return true;
    }

    /** The member's icon file goes once their purge commits ({@code MemberAccountDataCleaner}, before the row goes). */
    public void forget(Long userId) {
        profiles.findIconFile(userId).ifPresent(this::deleteAfterCommit);
    }

    private void deleteAfterCommit(String iconFile) {
        if (iconFile != null) {
            store.deleteAfterCommit(iconFile);
            store.deleteAfterCommit(LevelIconStore.nameBeside(iconFile));
        }
    }

    private static BusinessException refused() {
        return new BusinessException(HttpStatus.FORBIDDEN, BANNED);
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "닉네임 아이콘을 사용하지 않습니다.");
        }
    }

    private record Pictures(byte[] small, byte[] large) {
    }

    /** As PNGs: the picture fitted into twice the shown size, on a band exactly twice the shown height, and the large one. */
    private Pictures redraw(MultipartFile file) {
        int boxWidth = settings.maxWidth() * 2;
        int boxHeight = settings.height() * 2;
        var picture = UploadedPicture.read(file, "아이콘", settings.maxBytes(), ACCEPTED,
                Math.max(boxWidth, LARGE_WIDTH), Math.max(boxHeight, LARGE_HEIGHT));
        int drawnHeight = settings.drawnHeight(picture.getWidth(), picture.getHeight()) * 2;
        return new Pictures(UploadedPicture.png(UploadedPicture.fit(picture, boxWidth, drawnHeight, 0, boxHeight)),
                UploadedPicture.png(UploadedPicture.fit(picture, LARGE_WIDTH, LARGE_HEIGHT, 0, 0)));
    }
}
