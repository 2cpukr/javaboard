package com.javaboard.service.message;

import com.javaboard.dto.message.MessageReply;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * What the message form (web and app) offers its writer: an answer's title and the message answered as text to put
 * under it when they choose to, and the members they lately exchanged messages with, to pick a receiver from.
 */
@Service
public class MessageWriting {

    /** The most members {@link #recent} names. */
    public static final int RECENT = 5;

    /** How many of the newest messages of each box are looked at for {@link #recent}. */
    static final int LOOKED_AT = 50;

    static final String QUOTE_HEAD = "\n\n----- 이전 쪽지 -----\n";
    static final String CUT = "\n…(뒷부분 줄임)";
    private static final int TITLE_MAX = 200;

    private final MessageQueryService queries;
    private final MessageRepository messages;
    private final MemberDisplayNames displayNames;
    private final MemberLookup members;
    private final MessageBlockService blocks;
    private final MessageContentLimit limit;

    public MessageWriting(MessageQueryService queries, MessageRepository messages, MemberDisplayNames displayNames,
                          MemberLookup members, MessageBlockService blocks, MessageContentLimit limit) {
        this.queries = queries;
        this.messages = messages;
        this.displayNames = displayNames;
        this.members = members;
        this.blocks = blocks;
        this.limit = limit;
    }

    /**
     * An answer to message {@code messageId}: "Re: " in front of its title (once, cut to the title limit) and, for a
     * received one, its text as a quote. Opens the message like {@link MessageQueryService#open}, so only its sender
     * or receiver gets it.
     */
    @Transactional
    public MessageReply reply(Long userId, Long messageId) {
        var message = queries.open(userId, messageId);
        var title = message.title().startsWith("Re: ") ? message.title() : "Re: " + message.title();
        return new MessageReply(title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title,
                message.received() ? quote(message.counterpart(), message.sentAt(), message.content()) : "");
    }

    /**
     * Only the message answered: what it quoted itself is left out. A long one is cut so that the quote takes at most
     * four fifths of the text limit and leaves room for the answer.
     */
    private String quote(String sender, String sentAt, String content) {
        var text = content.replace("\r\n", "\n");
        int earlier = text.indexOf(QUOTE_HEAD);
        text = (earlier < 0 ? text : text.substring(0, earlier)).strip();
        var head = QUOTE_HEAD + "보낸 사람: " + sender + " (" + sentAt + ")\n\n";
        int room = Math.max(0, limit.maxLength() * 4 / 5 - head.length());
        if (text.length() > room) {
            int end = Math.max(0, room - CUT.length());
            if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            text = text.substring(0, end) + CUT;
        }
        return head + text;
    }

    /**
     * The nicknames of the members {@code userId} last exchanged messages with, newest first, at most {@value #RECENT},
     * from the messages still in their boxes; not themselves, the site or its mailings, nor anyone they cannot write to
     * now (withdrawn, stopped, a block on either side).
     */
    @Transactional(readOnly = true)
    public List<String> recent(Long userId) {
        var ids = Stream.concat(messages.recentSenders(userId, Limit.of(LOOKED_AT)).stream(),
                        messages.recentReceivers(userId, Limit.of(LOOKED_AT)).stream())
                .sorted(Comparator.comparing((Object[] row) -> (Long) row[0]).reversed())
                .map(row -> (Long) row[1]).filter(id -> !id.equals(userId)).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        var blocked = blocks.blockedEitherWay(userId, ids);
        var names = displayNames.of(ids);
        var nicknames = ids.stream().filter(id -> !blocked.contains(id)).map(names::get).filter(Objects::nonNull).toList();
        var active = members.activeByNickname(nicknames);
        return nicknames.stream().filter(active::containsKey).limit(RECENT).toList();
    }
}
