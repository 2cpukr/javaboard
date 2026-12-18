package com.javaboard.service.policy;

import com.javaboard.service.footer.FooterLink;
import com.javaboard.service.footer.FooterLinkSource;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The site's policy documents, in the order shown. Each keeps its current text as plain text in {@code site_settings}
 * (seeded empty); administrators edit it on {@code /admin/policies}. Sign-up asks for the REQUIRED agreements (the terms
 * of service and the consent to collecting personal data; the privacy policy is only linked, it discloses and is not
 * agreed to) and offers the OPTIONAL ones administrators switch on ({@code policy.<id>.enabled}, off at first), which
 * members change on their page. Add a document by adding it to {@link #DOCUMENTS}: its setting, public page, footer
 * link, admin form and, for an optional one, its sign-up and member page checkbox follow (a new required one also needs
 * its field in {@code PolicyConsentForm}).
 */
@Component("policyDocuments")
public class PolicyDocuments implements SiteSettingDefinitions, FooterLinkSource {

    /** The longest text a document may have, in characters. */
    public static final int MAX_LENGTH = 30_000;
    /** The terms of service: agreed to at sign-up, kept as {@code users.terms_agreed_at}. */
    public static final String TERMS = "terms";
    /** The privacy policy, shown to everyone (footer, member app). */
    public static final String PRIVACY = "privacy";
    /** The consent to collecting and using personal data: agreed to at sign-up, kept in {@code user_consents}. */
    public static final String COLLECTION = "collection";
    /** The consent a 상담 문의 board's form asks for (name and contact, also from visitors). */
    public static final String INQUIRY = "inquiry";

    private static final List<PolicyDocument> DOCUMENTS = List.of(
            new PolicyDocument(TERMS, "이용약관", "policy.terms", true, false, PolicyConsent.REQUIRED),
            new PolicyDocument(PRIVACY, "개인정보처리방침", "policy.privacy", true, true, PolicyConsent.NONE),
            new PolicyDocument(COLLECTION, "개인정보 수집·이용 동의", "policy.collection", false, false, PolicyConsent.REQUIRED),
            new PolicyDocument("marketing", "마케팅 정보 수신 동의", "policy.marketing", false, false, PolicyConsent.OPTIONAL),
            new PolicyDocument("third_party", "개인정보 제3자 제공 동의", "policy.third_party", false, false,
                    PolicyConsent.OPTIONAL),
            new PolicyDocument(INQUIRY, "상담 문의 개인정보 수집·이용 동의", "policy.inquiry", false, false, PolicyConsent.FORM));

    public List<PolicyDocument> all() {
        return DOCUMENTS;
    }

    /** The documents linked in the site footer. */
    public List<PolicyDocument> footer() {
        return DOCUMENTS.stream().filter(PolicyDocument::inFooter).toList();
    }

    /** The footer documents as site footer links, first and in their order. */
    @Override
    public List<FooterLink> footerLinks() {
        var documents = footer();
        return java.util.stream.IntStream.range(0, documents.size()).mapToObj(index -> new FooterLink(
                documents.get(index).title(), "/policies/" + documents.get(index).id(), documents.get(index).emphasized(),
                index)).toList();
    }

    /** The optional agreements, whether switched on or not. */
    public List<PolicyDocument> optional() {
        return DOCUMENTS.stream().filter(PolicyDocument::optional).toList();
    }

    public Optional<PolicyDocument> find(String id) {
        return DOCUMENTS.stream().filter(document -> document.id().equals(id)).findFirst();
    }

    @Override
    public String settingGroup() {
        return "약관·방침";
    }

    @Override
    public String settingsPage() {
        return "/admin/policies";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        for (var document : DOCUMENTS) {
            definitions.add(SiteSettingDefinition.text(document.settingKey(), "",
                    document.title() + " 본문 (관리자 > 약관·방침 화면에서 수정)"));
            if (document.optional()) {
                definitions.add(SiteSettingDefinition.bool(document.enabledKey(), false,
                        document.title() + "를 회원 가입·회원정보 수정에서 받을지 (관리자 > 약관·방침 화면에서 수정)"));
            }
        }
        return List.copyOf(definitions);
    }
}
