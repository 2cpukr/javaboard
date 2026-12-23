package com.javaboard.service.message;

import com.javaboard.dto.message.MessageBox;
import org.springframework.stereotype.Component;

/** The line a message box shows (web and app): how long messages stay, or in the kept box how many may be kept. */
@Component
public class MessageBoxNotice {

    private final MessageRetention retention;
    private final MessageKeeping keeping;

    public MessageBoxNotice(MessageRetention retention, MessageKeeping keeping) {
        this.retention = retention;
        this.keeping = keeping;
    }

    public String of(MessageBox box) {
        return box == MessageBox.KEPT
                ? "보관한 쪽지는 보관 기간이 지나도 지워지지 않습니다. 보관은 " + keeping.limit() + "통까지입니다."
                : "쪽지는 " + retention.period() + "이 지나면 자동으로 지워집니다. 남겨 둘 쪽지는 보관하세요.";
    }
}
