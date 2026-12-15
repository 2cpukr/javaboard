package com.javaboard.service.member.icon;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.level.LevelIconStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;

/**
 * Nickname icons (마이페이지 > 닉네임 아이콘), used only while administrators switch them on
 * ({@link MemberIconSettings}). An upload is a PNG, GIF or WebP up to {@link MemberIconSettings#maxKb()}; the site
 * redraws it as a PNG exactly twice the shown height and at most twice the widest width (a short, wide picture is
 * centred on a transparent band); pages show it with a "2x" srcset, at half its pixels, so it is the set height and
 * never wider than allowed. A changed size applies to icons uploaded afterwards. The
 * redraw also drops whatever the file carried besides the picture (location, comments). Files are kept with the level
 * icons ({@link LevelIconStore}, a new name each time, so browsers may keep them); the old file goes once the change
 * commits. The name is on {@code user_profiles.icon_file}, read with the author's name.
 */
@Service
public class MemberIconService {

    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.GIF, ImageType.WEBP);
    /** Pictures with a side longer than this are refused before decoding (an icon never needs more). */
    private static final int MAX_SIDE = 4_000;

    private final UserProfileRepository profiles;
    private final MemberLookup members;
    private final MemberIconSettings settings;
    private final LevelIconStore store;
    private final AuditRecorder auditRecorder;

    public MemberIconService(UserProfileRepository profiles, MemberLookup members, MemberIconSettings settings,
                             LevelIconStore store, AuditRecorder auditRecorder) {
        this.profiles = profiles;
        this.members = members;
        this.settings = settings;
        this.store = store;
        this.auditRecorder = auditRecorder;
    }

    public boolean enabled() {
        return settings.enabled();
    }

    /** Where the member's icon is shown from, {@code null} for none. */
    @Transactional(readOnly = true)
    public String url(Long userId) {
        return profiles.findIconFile(userId).map(store::urlOf).orElse(null);
    }

    /** Replaces the member's icon with the uploaded picture (400 on field {@code file} when it is not one we take). */
    @Transactional
    public void upload(Long userId, MultipartFile file) {
        requireEnabled();
        var user = members.requireActive(userId);
        byte[] png = redraw(read(file));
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
        var old = profiles.findIconFile(userId);
        if (old.isPresent()) {
            profiles.changeIconFile(userId, null);
            store.deleteAfterCommit(old.get());
            auditRecorder.recordMemberAction(AuditAction.MEMBER_ICON_UPDATE, user, "removed");
        }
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

    private BufferedImage read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalid("아이콘 그림 파일을 고르세요.");
        }
        int maxKb = settings.maxKb();
        if (file.getSize() > maxKb * 1024L) {
            throw invalid("아이콘 파일은 " + maxKb + "KB 이하여야 합니다.");
        }
        try {
            byte[] bytes = file.getBytes();
            var kind = ImageType.of(bytes).filter(ACCEPTED::contains)
                    .orElseThrow(() -> invalid("PNG, GIF, WebP 그림만 올릴 수 있습니다."));
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = input == null ? null : ImageIO.getImageReaders(input);
                if (readers == null || !readers.hasNext()) {
                    throw invalid("그림을 읽을 수 없습니다.");
                }
                var reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                        throw invalid("그림이 너무 큽니다. 가로·세로 " + MAX_SIDE + "px 이하로 올리세요.");
                    }
                    return reader.read(0);
                } finally {
                    reader.dispose();
                }
            } catch (IOException | RuntimeException exception) {
                if (exception instanceof BusinessException business) {
                    throw business;
                }
                throw invalid(kind.name() + " 그림을 읽을 수 없습니다.");
            }
        } catch (IOException exception) {
            throw invalid("그림을 읽을 수 없습니다.");
        }
    }

    /** The picture fitted into twice the shown size, on a band exactly twice the shown height, as a PNG. */
    private byte[] redraw(BufferedImage picture) {
        int boxHeight = settings.height() * 2;
        int boxWidth = settings.maxWidth() * 2;
        double scale = Math.min((double) boxWidth / picture.getWidth(), (double) boxHeight / picture.getHeight());
        int width = Math.max(1, (int) Math.round(picture.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(picture.getHeight() * scale));
        var band = new BufferedImage(width, boxHeight, BufferedImage.TYPE_INT_ARGB);
        var graphics = band.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(picture, 0, (boxHeight - height) / 2, width, height, null);
        } finally {
            graphics.dispose();
        }
        try {
            var out = new ByteArrayOutputStream();
            ImageIO.write(band, "png", out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not draw a nickname icon", exception);
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "file", message);
    }
}
