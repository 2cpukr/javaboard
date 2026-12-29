package com.javaboard.service.policy;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The site's policy documents, in the order shown. Each keeps its current text as plain text in {@code site_settings}
 * (seeded empty, or with the document's initial text); administrators edit it on {@code /admin/policies}. Sign-up asks for the REQUIRED agreements (the terms
 * of service and the consent to collecting personal data; the privacy policy is only linked, it discloses and is not
 * agreed to) and offers the OPTIONAL ones administrators switch on ({@code policy.<id>.enabled}, off at first), which
 * members change on their page. The footer links them through the administrator's {@code footer.links} (seeded with the
 * terms, privacy policy and e-mail harvesting refusal). Add a document by adding it to {@link #DOCUMENTS}: its setting,
 * public page, admin form and, for an optional one, its sign-up and member page checkbox follow (a new required one also needs
 * its field in {@code PolicyConsentForm}).
 */
@Component("policyDocuments")
public class PolicyDocuments implements SiteSettingDefinitions {

    /** Where the public pages are: {@code /legal/<id>} (user decision 2026-12-21; was {@code /policies/<id>}). */
    public static final String PAGES = "/legal/";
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
    /** The refusal of e-mail address harvesting (이메일무단수집거부), published like the privacy policy. */
    public static final String EMAIL_REFUSAL = "email_refusal";
    /** The notice Korean sites customarily post (정보통신망법 제50조의2); a new site starts with it. */
    static final String EMAIL_REFUSAL_TEXT = """
            본 웹사이트에 게시된 이메일 주소가 전자우편 수집 프로그램이나 그 밖의 기술적 장치를 이용하여 무단으로 수집되는 것을 거부하며, \
            이를 위반할 경우 정보통신망 이용촉진 및 정보보호 등에 관한 법률에 따라 형사 처벌될 수 있음을 유념하시기 바랍니다.""";

    private static final List<PolicyDocument> DOCUMENTS = List.of(
            new PolicyDocument(TERMS, "이용약관", "policy.terms", PolicyConsent.REQUIRED),
            new PolicyDocument(PRIVACY, "개인정보처리방침", "policy.privacy", PolicyConsent.NONE),
            new PolicyDocument(EMAIL_REFUSAL, "이메일무단수집거부", "policy.email_refusal", PolicyConsent.NONE, EMAIL_REFUSAL_TEXT),
            new PolicyDocument(COLLECTION, "개인정보 수집·이용 동의", "policy.collection", PolicyConsent.REQUIRED),
            new PolicyDocument("marketing", "마케팅 정보 수신 동의", "policy.marketing", PolicyConsent.OPTIONAL),
            new PolicyDocument("third_party", "개인정보 제3자 제공 동의", "policy.third_party", PolicyConsent.OPTIONAL),
            new PolicyDocument(INQUIRY, "상담 문의 개인정보 수집·이용 동의", "policy.inquiry", PolicyConsent.FORM));

    public List<PolicyDocument> all() {
        return DOCUMENTS;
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
        return SettingGroups.POLICY;
    }

    @Override
    public String settingsPage() {
        return "/admin/policies";
    }

    /** A text is published as a version ({@link PolicyPublishing}), never put back from a file; 사용 is one like any other. */
    @Override
    public boolean inFile(String key) {
        return DOCUMENTS.stream().noneMatch(document -> document.settingKey().equals(key));
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        for (var document : DOCUMENTS) {
            definitions.add(SiteSettingDefinition.text(document.settingKey(), document.initialText(),
                    document.title() + " 본문 (관리자 > 약관·방침 화면에서 수정)"));
            if (document.optional()) {
                definitions.add(SiteSettingDefinition.bool(document.enabledKey(), false,
                        document.title() + "를 회원 가입·내 정보에서 받을지 (관리자 > 약관·방침 화면에서 수정)"));
            }
        }
        return List.copyOf(definitions);
    }

    /** The public page of document {@code id}, e.g. {@code /legal/terms}. */
    public static String page(String id) {
        return PAGES + id;
    }
}
