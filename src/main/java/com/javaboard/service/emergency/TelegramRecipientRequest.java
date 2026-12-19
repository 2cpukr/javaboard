package com.javaboard.service.emergency;

import com.javaboard.domain.emergency.TelegramRecipient;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A Telegram recipient as the 긴급 알림 screen sends it: a name, the chat id and the alert kinds checked. */
public record TelegramRecipientRequest(
        @NotBlank(message = "이름을 입력하세요.") @Size(max = TelegramRecipient.MAX_NAME, message = "이름은 50자까지 쓸 수 있습니다.")
        String name,
        @NotBlank(message = "chat id를 입력하세요.")
        @Pattern(regexp = "\\s*-?\\d{1,20}\\s*", message = "chat id는 숫자입니다(그룹은 -로 시작). @아이디는 쓸 수 없습니다.")
        String chatId,
        @NotNull(message = "받을 알림을 고르세요.") @Size(max = 20, message = "받을 알림이 너무 많습니다.")
        List<String> kinds) {
}
