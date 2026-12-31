package com.javaboard.service.ai;

import com.javaboard.dto.ai.AiChoiceRequest;
import com.javaboard.dto.ai.AiModelRequest;
import com.javaboard.dto.ai.AiPricesRequest;
import com.javaboard.dto.ai.AiSettingsView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

/**
 * The AI 설정 screen (menu {@value #MENU}, super administrators only, as it decides what is paid for): which model is asked
 * ({@link AiChat}), and the models to choose from with their prices ({@link AiModels}). Saved through {@link SettingChanges}
 * (audited by key).
 */
@Service
public class AiAdminService {

    public static final String MENU = "ai";
    static final String CHOOSE = "쓸 모델을 다시 고르세요.";
    static final String UNKNOWN_AI = "AI를 고르세요.";
    static final String KNOWN = "이미 있는 모델입니다.";
    static final String FULL = "모델은 " + AiModels.MAX + "개까지 둘 수 있습니다. 안 쓰는 것을 지우고 더하세요.";
    static final String NOT_AS_TOLD = "이 모델은 정해진 형식으로 답하지 못해 쓸 수 없습니다.";
    static final String USED = "쓰는 중인 모델은 지울 수 없습니다. 다른 모델을 고른 뒤에 지우세요.";
    private static final String TEST_RULES = "다음 JSON 객체 하나로만 답한다: {\"ok\": true}";
    private static final int TEST_TOKENS = 100;

    private final AiChat ai;
    private final AiModels models;
    private final AiServices services;
    private final SettingChanges changes;
    private final NewTransaction transaction;

    AiAdminService(AiChat ai, AiModels models, AiServices services, SettingChanges changes, NewTransaction transaction) {
        this.ai = ai;
        this.models = models;
        this.services = services;
        this.changes = changes;
        this.transaction = transaction;
    }

    @Transactional(readOnly = true)
    public AiSettingsView view() {
        return new AiSettingsView(ai.first().get(), ai.first().choices(), ai.second().get(), ai.second().choices(),
                models.all().stream().map(this::shown).toList(),
                services.all().stream().map(service -> new AiSettingsView.Ai(service.id(), service.name(), service.configured())).toList());
    }

    private AiSettingsView.Model shown(AiModels.Model model) {
        var service = services.of(model.ai()).orElseThrow();
        return new AiSettingsView.Model(model.id(), service.name(), model.name(), service.configured(), service.keyName(),
                model.input().toPlainString(), model.output().toPlainString(), models.used(model.id()));
    }

    @Transactional
    public void choose(AiChoiceRequest request) {
        if (request.first() == null || request.second() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, CHOOSE);
        }
        changes.saveIfChanged(ai.first().key(), ai.first().get(), request.first());
        changes.saveIfChanged(ai.second().key(), ai.second().get(), request.second());
    }

    @Transactional
    public void price(AiPricesRequest request) {
        save(models.all().stream().map(model -> {
            var asked = request.prices().get(model.id());
            return asked == null ? model : new AiModels.Model(model.ai(), model.name(), price(null, asked.input()), price(null, asked.output()));
        }).toList());
    }

    /**
     * Puts a model on the list once it has answered a short question. Nothing asks it until it is chosen. Waits for the AI,
     * so not in a transaction.
     */
    public void add(AiModelRequest request) {
        var service = services.of(request.ai() == null ? "" : request.ai())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "ai", UNKNOWN_AI));
        var name = AiModels.name(request.name()).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "name", AiModels.INVALID_NAME));
        var model = new AiModels.Model(service.id(), name, price("input", request.input()), price("output", request.output()));
        requireRoom(model);
        if (!service.configured()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "ai", "서버 .env에 " + service.keyName() + "가 없어서 확인할 수 없습니다. 키를 넣고 다시 시작한 뒤에 더하세요.");
        }
        requireAnswer(model);
        transaction.run(() -> {
            requireRoom(model);
            save(Stream.concat(models.all().stream(), Stream.of(model)).toList());
        });
    }

    private void requireRoom(AiModels.Model model) {
        var known = models.all();
        if (known.stream().anyMatch(one -> one.id().equals(model.id()))) {
            throw new BusinessException(HttpStatus.CONFLICT, "name", KNOWN);
        }
        if (known.size() >= AiModels.MAX) {
            throw new BusinessException(HttpStatus.CONFLICT, FULL);
        }
    }

    private void requireAnswer(AiModels.Model model) {
        try {
            if (ai.askOne(model, TEST_RULES, "확인", TEST_TOKENS).json().isEmpty()) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "name", NOT_AS_TOLD);
            }
        } catch (AiChat.Refused | AiChat.Unavailable e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "name", AiTryOut.why(e, model));
        }
    }

    @Transactional
    public void remove(String id) {
        var left = models.all().stream().filter(model -> !model.id().equals(id)).toList();
        if (left.size() == models.all().size()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "그런 모델이 없습니다. 화면을 다시 여세요.");
        }
        if (models.used(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, USED);
        }
        save(left);
    }

    private void save(List<AiModels.Model> list) {
        changes.saveIfChanged(AiModels.KEY, AiModels.text(models.all()), AiModels.text(list));
    }

    private static BigDecimal price(String field, String typed) {
        return AiModels.price(typed).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, field, AiModels.INVALID_PRICE));
    }
}
