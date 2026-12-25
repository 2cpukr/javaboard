package com.javaboard.dto.app;

import com.javaboard.dto.member.RegisterForm;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Signing up in the app: the web's sign-up form (same rules and agreements: {@code agreeTerms},
 * {@code agreeCollection}, {@code optionalConsents}) plus the age confirmation the app asks for and the device name.
 */
@Schema(description = "앱 회원가입 요청: 웹 가입 양식과 같은 칸 + 14세 이상 확인")
public class AppRegisterRequest extends RegisterForm {

    @Over14Field
    @Schema(description = "만 14세 이상임을 확인함(필수, true)")
    private Boolean over14;

    @Size(max = 100)
    @Schema(description = "기기 이름(선택)")
    private String deviceName;

    public Boolean getOver14() { return over14; }
    public String getDeviceName() { return deviceName; }

    public void setOver14(Boolean over14) { this.over14 = over14; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
}
