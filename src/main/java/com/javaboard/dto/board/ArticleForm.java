package com.javaboard.dto.board;

import com.javaboard.dto.common.CoreAddress;
import com.javaboard.dto.common.VisibleText;
import com.javaboard.service.board.LongEnough;
import com.javaboard.service.board.MinimumLengths;
import com.javaboard.service.board.WithinContentLimit;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.dto.poll.PollForm;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The post form (new post, reply, edit). {@code notice} counts only for board managers on a first post. {@code files}
 * are new attachments (empty parts are left out) and {@code removeFiles} the ids of attachments to take off on edit;
 * the attachment module checks them against the board's rules. On a board with the web editor {@code contentDoc} is the
 * editor's document (JSON) and {@code content} its plain text as the browser saw it; the editor module checks the
 * document and sets the text the server derives from it. {@code extras} holds the board skin's own fields, {@code poll} and
 * {@code giveaway} the poll and the giveaway or ladder made with a new post ({@code null}: none; their modules make them).
 */
public class ArticleForm implements HoldsLinks {

    /** A link's address in the editor's document. */
    private static final Pattern HREF = Pattern.compile("\"href\"\\s*:\\s*\"https?://[^\"\\\\]{1,2000}\"");

    @VisibleText(message = "제목을 입력하세요.")
    @LongEnough(MinimumLengths.Kind.TITLE)
    @Size(max = 200, message = "제목은 200자 이하로 입력하세요.")
    @PlainText(message = "제목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NoBannedWords
    private String title;

    @VisibleText(message = "내용을 입력하세요.")
    @LongEnough(MinimumLengths.Kind.CONTENT)
    @WithinContentLimit
    @PlainText(multiline = true, message = "내용에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content;

    @WithinContentLimit(document = true)
    private String contentDoc;

    private final Map<String, String> changedLinks = new LinkedHashMap<>();

    private boolean notice;

    /** Asked for by the author; counts only where the board lets authors choose ({@code SecretMode}). */
    private boolean secret;

    /** Not said by the sender (an app that does not know the field), so an edit leaves the post's own. */
    private boolean noticeUnsaid;
    private boolean secretUnsaid;

    /** The post a new one starts from ({@link #startFrom}): its files are copied, except {@link #removeFiles}. */
    private Long startedFrom;

    private List<MultipartFile> files = new ArrayList<>();

    private List<Long> removeFiles = new ArrayList<>();

    /** The values of the board skin's own fields by field name ({@code extras[price]}), checked by {@code SkinFields}. */
    private Map<String, String> extras = new LinkedHashMap<>();

    @Valid
    private PollForm poll;

    @Valid
    private GiveawayForm giveaway;

    public ArticleForm() {
    }

    public ArticleForm(String title, String content, boolean notice) {
        this.title = title;
        setContent(content);
        this.notice = notice;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title == null ? null : title.strip(); }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? null : CoreAddress.in(content.stripTrailing(), changedLinks::putIfAbsent); }
    @Override
    public void changeLinks(UnaryOperator<String> change) {
        setContent(change.apply(content));
        setContentDoc(change.apply(contentDoc));
    }
    @Override
    public Map<String, String> changedLinks() { return changedLinks; }
    public String getContentDoc() { return contentDoc; }
    /** The addresses of its links stripped here too, as those behind words are not in {@code content}. */
    public void setContentDoc(String contentDoc) {
        this.contentDoc = contentDoc == null ? null : HREF.matcher(contentDoc)
                .replaceAll(href -> Matcher.quoteReplacement(CoreAddress.in(href.group(), changedLinks::putIfAbsent)));
    }
    public boolean isNotice() { return notice; }
    public boolean isSecret() { return secret; }
    public void setSecret(boolean secret) { this.secret = secret; }
    public void setNotice(boolean notice) { this.notice = notice; }
    /** Marks what the sender did not say; no setters, so a web form cannot send these. */
    public void leaveUnsaid(boolean notice, boolean secret) {
        this.noticeUnsaid = notice;
        this.secretUnsaid = secret;
    }
    /** On an edit, what was not said becomes what the post has now. */
    public void fillUnsaid(boolean postNotice, boolean postSecret) {
        this.notice = noticeUnsaid ? postNotice : notice;
        this.secret = secretUnsaid ? postSecret : secret;
    }
    /** This new post was made from another post of the same board (다시 올리기); no setter, so a sender cannot say it. */
    public void startFrom(Long articleId) { this.startedFrom = articleId; }
    public Long getStartedFrom() { return startedFrom; }
    /** The new files actually chosen. */
    public List<MultipartFile> getFiles() {
        return files.stream().filter(file -> file != null && !file.isEmpty()).toList();
    }
    public void setFiles(List<MultipartFile> files) { this.files = files == null ? new ArrayList<>() : new ArrayList<>(files); }
    public Map<String, String> getExtras() { return extras; }
    public void setExtras(Map<String, String> extras) { this.extras = extras == null ? new LinkedHashMap<>() : new LinkedHashMap<>(extras); }
    public PollForm getPoll() { return poll; }
    public void setPoll(PollForm poll) { this.poll = poll; }
    public GiveawayForm getGiveaway() { return giveaway; }
    public void setGiveaway(GiveawayForm giveaway) { this.giveaway = giveaway; }
    public List<Long> getRemoveFiles() { return removeFiles; }
    public void setRemoveFiles(List<Long> removeFiles) {
        this.removeFiles = removeFiles == null ? new ArrayList<>() : new ArrayList<>(removeFiles);
    }
}
