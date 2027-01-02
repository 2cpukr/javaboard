package com.javaboard.service.member;

import com.javaboard.repository.member.BioText;
import com.javaboard.repository.member.MemberBioRepository;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/**
 * Members' profile texts and signatures, for the administrator's word search. A hit is named by the member's nickname
 * and links to the admin member list searched for it, where the edit dialog changes both texts. The addresses behind a profile's links are searched too.
 */
@Component
public class BioWordScan implements WordScanSource {

    private final MemberBioRepository bios;
    private final BioDocuments documents;

    public BioWordScan(MemberBioRepository bios, BioDocuments documents) {
        this.bios = bios;
        this.documents = documents;
    }

    @Override
    public String kind() {
        return "bio";
    }

    @Override
    public String label() {
        return "자기소개·서명";
    }

    @Override
    public int order() {
        return 35;
    }

    @Override
    public int scan(Predicate<WordScanItem> visitor) {
        return WordScanPages.scan((before, size) -> bios.findTextsBefore(before, Limit.of(size)), BioText::userId,
                row -> new WordScanItem(documents.words(row.text(), row.bioDoc()), row.nickname(), "", NicknameWordScan.memberListLink(row.nickname()),
                        row.updatedAt()), visitor);
    }
}
