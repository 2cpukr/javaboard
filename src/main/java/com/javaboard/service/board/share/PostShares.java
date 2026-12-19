package com.javaboard.service.board.share;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Builds a post page's {@link ShareView}: the enabled {@link ShareTarget}s in order, and the post's address, title,
 * description and picture for link previews and share cards. Only what anyone could read goes out: a secret post shares
 * "비밀글입니다", and a post on a board visitors may not read shares its title only (no text, no picture), since the
 * preview is shown to people who may not be members.
 */
@Service
public class PostShares {

    static final int DESCRIPTION = 120;
    static final String SECRET_TITLE = "비밀글입니다";
    static final String SITE_TITLE = "site.title";
    static final String ICON = "/site-ui/icons/favicon-192.png";

    private final List<ShareTarget> targets;
    private final BoardAccess access;
    private final CachedSetting<String> siteTitle;
    private final SiteIcon siteIcon;

    public PostShares(List<ShareTarget> targets, BoardAccess access, SiteSettingRepository settings, SiteIcon siteIcon,
                      @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.siteIcon = siteIcon;
        this.targets = targets.stream().sorted(Comparator.comparingInt(ShareTarget::order)).toList();
        this.access = access;
        this.siteTitle = new CachedSetting<>(settings, SITE_TITLE,
                value -> Optional.ofNullable(value).map(String::strip).filter(title -> !title.isEmpty()), "Javaboard",
                settingsCacheTtl);
    }

    /** The targets the post page shows now. */
    public List<ShareTarget> enabled() {
        return targets.stream().filter(ShareTarget::enabled).toList();
    }

    public ShareView of(Board board, ArticleView article, PostAttachments attachments) {
        var base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        var url = base + "/boards/" + board.getCode() + "/" + article.id();
        boolean open = !article.secret() && access.permissions(null, board).read();
        var title = article.secret() ? SECRET_TITLE : article.title();
        var description = open ? excerpt(article.content()) : "";
        // No picture of its own (or not one to show): the site icon, the uploaded one when there is one.
        var icon = Optional.ofNullable(siteIcon.url()).orElse(ICON);
        var image = base + (open ? attachments.images().stream().map(view -> view.imageUrl()).filter(Objects::nonNull)
                .findFirst().orElse(icon) : icon);
        var shown = enabled();
        var buttons = shown.stream().map(target -> new ShareView.Button(target.key(), target.label(), target.icon()))
                .toList();
        var scripts = shown.stream().map(ShareTarget::script).filter(Objects::nonNull).distinct().toList();
        return new ShareView(url, title, description, image, siteTitle.get(), buttons, scripts);
    }

    /** The start of the post's text on one line, at most {@value #DESCRIPTION} characters. */
    static String excerpt(String content) {
        if (content == null) {
            return "";
        }
        var line = content.replaceAll("\\s+", " ").strip();
        return line.length() <= DESCRIPTION ? line : line.substring(0, DESCRIPTION - 1).stripTrailing() + "…";
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (SITE_TITLE.equals(event.key())) {
            siteTitle.evict();
        }
    }
}
