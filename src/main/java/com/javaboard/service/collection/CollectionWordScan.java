package com.javaboard.service.collection;

import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.repository.collection.PostCollectionRepository.FooterText;
import com.javaboard.service.member.NicknameWordScan;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/** Collections' footers, for the administrator's word search; a hit links to the member in the admin member list. */
@Component
class CollectionWordScan implements WordScanSource {

    private final PostCollectionRepository collections;

    CollectionWordScan(PostCollectionRepository collections) {
        this.collections = collections;
    }

    @Override
    public String kind() {
        return "collection-footer";
    }

    @Override
    public String label() {
        return "글 모음 꼬리말";
    }

    @Override
    public int order() {
        return 36;
    }

    @Override
    public int scan(Predicate<WordScanItem> visitor) {
        return WordScanPages.scan((before, size) -> collections.findFootersBefore(before, Limit.of(size)),
                FooterText::collectionId, row -> new WordScanItem(row.text(), row.nickname(), "",
                        NicknameWordScan.memberListLink(row.nickname()), row.updatedAt()), visitor);
    }
}
