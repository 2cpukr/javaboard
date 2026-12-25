package com.javaboard.dto.message;

import com.javaboard.dto.common.VisibleText;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.WithinContentLimit;
import com.javaboard.service.message.MessageContentLimit;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * The message form: receivers by exact nickname (each gets a one-to-one message of their own), title and text.
 * The photos ({@code files}) come only as multipart. Nicknames are trimmed, blanks dropped and repeats kept once.
 */
public class MessageForm {

    public static final int MAX_RECIPIENTS = 10;

    @NotEmpty(message = "받는 사람을 입력하세요.")
    @Size(max = MAX_RECIPIENTS, message = "받는 사람은 한 번에 " + MAX_RECIPIENTS + "명까지 지정할 수 있습니다.")
    private List<String> recipients = new ArrayList<>();

    @VisibleText(message = "제목을 입력하세요.")
    @Size(max = 200, message = "제목은 200자 이하로 입력하세요.")
    @PlainText(message = "제목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NoBannedWords
    private String title;

    @VisibleText(message = "내용을 입력하세요.")
    @WithinContentLimit(limit = MessageContentLimit.class)
    @PlainText(multiline = true, message = "내용에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content;

    @JsonIgnore
    private List<MultipartFile> files = new ArrayList<>();

    public MessageForm() {
    }

    public MessageForm(List<String> recipients, String title) {
        setRecipients(recipients);
        this.title = title;
    }

    public List<String> getRecipients() { return recipients; }

    public void setRecipients(List<String> recipients) {
        var names = new LinkedHashSet<String>();
        if (recipients != null) {
            recipients.stream().filter(Objects::nonNull).map(AccountRules::normalizeNickname)
                    .filter(name -> !name.isEmpty()).forEach(names::add);
        }
        this.recipients = new ArrayList<>(names);
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title == null ? null : title.strip(); }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? null : content.stripTrailing(); }

    /** The photos actually chosen. */
    public List<MultipartFile> getFiles() {
        return files.stream().filter(file -> file != null && !file.isEmpty()).toList();
    }

    public void setFiles(List<MultipartFile> files) { this.files = files == null ? new ArrayList<>() : new ArrayList<>(files); }
}
