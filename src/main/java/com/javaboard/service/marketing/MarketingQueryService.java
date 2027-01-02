package com.javaboard.service.marketing;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.marketing.MarketingViews;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.MemberGroupAdminService;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/** The screen mailings are written on: what its form offers and the mailings not over yet. What became of them: {@link MarketingStatsService}. */
@Service
public class MarketingQueryService {

    /** Editor features a mailing cannot use: images are kept by the post or popup they belong to. */
    private static final List<String> LEFT_OUT = List.of("image");

    private final MarketingCampaignRepository campaigns;
    private final MarketingCampaignViews views;
    private final MarketingSenders senders;
    private final MemberLevels levels;
    private final MemberGroupAdminService groups;
    private final EditorFeatures features;

    public MarketingQueryService(MarketingCampaignRepository campaigns, MarketingCampaignViews views,
                                 MarketingSenders senders, MemberLevels levels, MemberGroupAdminService groups,
                                 EditorFeatures features) {
        this.campaigns = campaigns;
        this.views = views;
        this.senders = senders;
        this.levels = levels;
        this.groups = groups;
        this.features = features;
    }

    /** The mailings that are not over yet: waiting for their time, or being sent. */
    @Transactional(readOnly = true)
    public List<MarketingViews.Campaign> waiting() {
        return views.of(campaigns.findWaiting());
    }

    public List<MarketingViews.Channel> channels() {
        return Arrays.stream(MarketingChannel.values())
                .map(channel -> new MarketingViews.Channel(channel.name(), channel.label(), senders.ready(channel))).toList();
    }

    @Transactional(readOnly = true)
    public List<MarketingViews.Choice> levelChoices() {
        return levels.all().stream().filter(level -> level.level() > MemberLevels.VISITOR).map(level -> new MarketingViews.Choice(String.valueOf(level.level()),
                level.level() + " " + level.name())).toList();
    }

    @Transactional(readOnly = true)
    public List<MarketingViews.Choice> groupChoices() {
        return groups.findAll().stream().filter(group -> group.active())
                .map(group -> new MarketingViews.Choice(String.valueOf(group.id()), group.name())).toList();
    }

    /** Whether the site asks for marketing consent now (off: nothing can be sent). */
    public boolean consentAsked() {
        return senders.consentAsked();
    }

    /** The web editor of the form: the features allowed now, without images. */
    public EditorFormView editor() {
        var form = features.form(RichDocuments.fromText(""), "/admin/marketing", 0);
        return new EditorFormView(true, form.doc(), form.features().stream().filter(key -> !LEFT_OUT.contains(key)).toList(),
                form.phoneTools(), form.colors(), form.uploadUrl(), form.imageUrl(), 0, form.imageMaxSize(), false);
    }
}
