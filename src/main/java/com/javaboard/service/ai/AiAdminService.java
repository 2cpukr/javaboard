package com.javaboard.service.ai;

import com.javaboard.dto.ai.AiChoiceRequest;
import com.javaboard.dto.ai.AiPricesRequest;
import com.javaboard.dto.ai.AiSettingsView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The AI 설정 screen (menu {@value #MENU}, super administrators only, as it decides what is paid for): which AI is asked
 * ({@link AiChat}) and what each costs ({@link AiPrices}). Saved through {@link SettingChanges} (audited by key).
 */
@Service
public class AiAdminService {

    public static final String MENU = "ai";
    private static final String CHOOSE = "쓸 AI를 다시 고르세요.";

    private final AiChat ai;
    private final AiPrices prices;
    private final SettingChanges changes;

    public AiAdminService(AiChat ai, AiPrices prices, SettingChanges changes) {
        this.ai = ai;
        this.prices = prices;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public AiSettingsView view() {
        return new AiSettingsView(ai.first(), AiChat.firstChoices(), ai.second(), AiChat.secondChoices(),
                ai.known().stream().map(known -> {
                    var price = prices.of(known.id());
                    return new AiSettingsView.Ai(known.id(), known.name(), known.model(), known.hasKey(), known.keyName(),
                            price.input().toPlainString(), price.output().toPlainString());
                }).toList());
    }

    @Transactional
    public void choose(AiChoiceRequest request) {
        if (request.first() == null || request.second() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, CHOOSE);
        }
        changes.saveIfChanged(AiChat.FIRST_KEY, ai.first(), request.first());
        changes.saveIfChanged(AiChat.SECOND_KEY, ai.second(), request.second());
    }

    @Transactional
    public void price(AiPricesRequest request) {
        for (var known : ai.known()) {
            var asked = request.prices().get(known.id());
            if (asked == null) {
                continue;
            }
            var now = prices.of(known.id());
            changes.saveIfChanged(AiPrices.inputKey(known.id()), now.input().toPlainString(), checked(asked.input()));
            changes.saveIfChanged(AiPrices.outputKey(known.id()), now.output().toPlainString(), checked(asked.output()));
        }
    }

    private static String checked(String price) {
        return AiPrices.normalize(price).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, AiPrices.INVALID));
    }
}
