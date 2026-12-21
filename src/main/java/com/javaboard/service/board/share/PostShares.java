package com.javaboard.service.board.share;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.service.mail.SiteAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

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
    /** An editor picture as the site writes it: {@code <img src="/boards/<code>/images/<id>" ...>}. */
    private static final Pattern EDITOR_IMAGE = Pattern.compile("<img src=\"(/boards/[^/\"]+/images/\\d+)\"");

    private final List<ShareTarget> targets;
    private final BoardAccess access;
    private final CachedSetting<String> siteTitle;
    private final SiteIcon siteIcon;
    private final SiteAddress address;

    public PostShares(List<ShareTarget> targets, BoardAccess access, SettingCache settings, SiteIcon siteIcon,
                      SiteAddress address, @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.siteIcon = siteIcon;
        this.address = address;
        this.targets = targets.stream().sorted(Comparator.comparingInt(ShareTarget::order)).toList();
        this.access = access;
        this.siteTitle = settings.of(SITE_TITLE,
                value -> Optional.ofNullable(value).map(String::strip).filter(title -> !title.isEmpty()), "Javaboard",
                settingsCacheTtl);
    }

    /** The targets the post page shows now. */
    public List<ShareTarget> enabled() {
        return targets.stream().filter(ShareTarget::enabled).toList();
    }

    public ShareView of(Board board, ArticleView article, PostAttachments attachments) {
        // The set site address when there is one, so a post has one canonical address however it was reached.
        var base = address.current();
        var url = base + "/boards/" + board.getCode() + "/" + article.id();
        boolean open = !article.secret() && access.permissions(null, board).read();
        var title = article.secret() ? SECRET_TITLE : article.title();
        var description = open ? excerpt(article.content()) : "";
        // No picture of its own (or not one to show): the site icon, the uploaded one when there is one.
        var icon = Optional.ofNullable(siteIcon.url()).orElse(ICON);
        // Its first attached picture, else the first picture in the web editor's text (design review 21, R09).
        var image = base + (open ? attachments.images().stream().map(view -> view.imageUrl()).filter(Objects::nonNull)
                .findFirst().or(() -> editorImage(article.contentHtml())).orElse(icon) : icon);
        var shown = enabled();
        var buttons = shown.stream().map(target -> new ShareView.Button(target.key(), target.label(), target.icon()))
                .toList();
        var scripts = shown.stream().map(ShareTarget::script).filter(Objects::nonNull).distinct().toList();
        return new ShareView(url, title, description, image, siteTitle.get(), buttons, scripts);
    }

    /** The address of the first picture in a web editor post's HTML (made by the site, ImageNode), if any. */
    static Optional<String> editorImage(String contentHtml) {
        if (contentHtml == null) {
            return Optional.empty();
        }
        var found = EDITOR_IMAGE.matcher(contentHtml);
        return found.find() ? Optional.of(found.group(1)) : Optional.empty();
    }

    /** The start of the post's text on one line, at most {@value #DESCRIPTION} characters. */
    static String excerpt(String content) {
        if (content == null) {
            return "";
        }
        var line = content.replaceAll("\\s+", " ").strip();
        return line.length() <= DESCRIPTION ? line : line.substring(0, DESCRIPTION - 1).stripTrailing() + "…";
    }
}
