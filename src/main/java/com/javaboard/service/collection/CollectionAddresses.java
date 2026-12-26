package com.javaboard.service.collection;

import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollection.AddressChange;
import com.javaboard.domain.collection.PostCollectionOldAddress;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionOldAddressRepository;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.wordfilter.WordFilter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The address a member gives their collection: first come, first served, never their own username. Before a post was
 * ever put in it changes freely and what is left behind is free for others; after that it changes once
 * ({@link AddressChange}), and what is left behind keeps leading to the collection.
 */
@Service
public class CollectionAddresses {

    public enum Result {
        SAVED,
        /** This would be the last change: nothing is saved until the member confirms it. */
        CONFIRM
    }

    /** Words the site's own addresses have or might, besides the banned words of nicknames ("admin", ...). */
    private static final Set<String> RESERVED = Set.of("theme", "images", "image", "api", "www", "root", "system", "staff",
            "manager", "official", "support", "help", "login", "logout", "signup", "notice", "collection", "collections", "moum", "mypage");

    private final PostCollectionRepository collections;
    private final PostCollectionOldAddressRepository oldAddresses;
    private final CollectionEditor editor;
    private final MemberLookup members;
    private final WordFilter words;

    public CollectionAddresses(PostCollectionRepository collections, PostCollectionOldAddressRepository oldAddresses,
                               CollectionEditor editor, MemberLookup members, WordFilter words) {
        this.collections = collections;
        this.oldAddresses = oldAddresses;
        this.editor = editor;
        this.members = members;
        this.words = words;
    }

    @Transactional(readOnly = true)
    public List<String> old(PostCollection collection) {
        return oldAddresses.findAddresses(collection.getId());
    }

    /** How the address is written: what was typed, without spaces around and in small letters. */
    public static String written(String typed) {
        return typed == null ? "" : typed.strip().toLowerCase(Locale.ROOT);
    }

    /** @param confirmed the member was told that this is the last change */
    @Transactional
    public Result change(Long memberId, String typed, boolean confirmed) {
        var address = written(typed);
        // Holds the member, so two changes at once cannot both be the last one.
        var collection = editor.prepare(memberId);
        if (address.equals(collection.getPublicKey())) {
            return Result.SAVED;
        }
        var change = collection.addressChange();
        if (change == AddressChange.NONE) {
            throw refused(HttpStatus.CONFLICT, "주소를 이미 바꿔서 더 바꿀 수 없습니다.");
        }
        requireAllowed(address, members.requireActive(memberId).getUsername());
        // In this order: another member's address that is being left behind right now is then in one of the two.
        if (collections.existsByPublicKey(address) || oldAddresses.existsByAddress(address)) {
            throw taken();
        }
        if (change == AddressChange.LAST && !confirmed) {
            return Result.CONFIRM;
        }
        try {
            editor.change(memberId, "address", own -> {
                if (own.hadPost()) {
                    oldAddresses.save(new PostCollectionOldAddress(own.getId(), own.getPublicKey()));
                }
                own.changeAddress(address);
                collections.saveAndFlush(own);
            });
        } catch (DataIntegrityViolationException takenMeanwhile) {
            throw taken();
        }
        return Result.SAVED;
    }

    private void requireAllowed(String address, String username) {
        if (!CollectionKey.choosable(address)) {
            throw refused(HttpStatus.BAD_REQUEST, "영어 소문자, 숫자, 하이픈(-)으로 3~20자를 써 주세요. 하이픈은 처음과 끝에 쓸 수 없습니다.");
        }
        // Only the member's own: refusing others' would tell which usernames there are.
        if (plain(address).equals(plain(username))) {
            throw refused(HttpStatus.BAD_REQUEST, "로그인 아이디는 주소로 쓸 수 없습니다. 주소는 다른 사람에게 보입니다.");
        }
        if (RESERVED.contains(address) || words.findInNickname(address).isPresent() || words.findInContent(address).isPresent()) {
            throw refused(HttpStatus.BAD_REQUEST, "주소로 쓸 수 없는 말입니다. 다른 주소를 써 주세요.");
        }
    }

    /** Letters and digits alone, so that {@code my-id} does not pass for {@code my_id}. */
    private static String plain(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static BusinessException taken() {
        return refused(HttpStatus.CONFLICT, "이미 쓰는 주소입니다. 다른 주소를 써 주세요.");
    }

    private static BusinessException refused(HttpStatus status, String message) {
        return new BusinessException(status, message);
    }
}
