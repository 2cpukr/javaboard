package com.javaboard.dto.app;

import com.javaboard.dto.member.SocialSignupForm;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Signing up with an SNS account in the app: the web's SNS sign-up form (nickname, email and the agreements) plus the
 * ticket of the waiting account with its verifier, the age confirmation the app asks for and the device name.
 */
@Schema(description = "앱 SNS 회원가입 요청: 웹 SNS 가입 양식과 같은 칸 + 14세 이상 확인")
public class AppSocialRegisterRequest extends SocialSignupForm {

    @Schema(description = "앱 주소로 받은 signup")
    private String ticket;

    @Schema(description = "시작할 때 보낸 challenge의 원래 값")
    private String verifier;

    @Over14Field
    @Schema(description = "만 14세 이상임을 확인함(필수, true)")
    private Boolean over14;

    @Size(max = 100)
    @Schema(description = "기기 이름(선택)")
    private String deviceName;

    public String getTicket() { return ticket; }
    public String getVerifier() { return verifier; }
    public Boolean getOver14() { return over14; }
    public String getDeviceName() { return deviceName; }

    public void setTicket(String ticket) { this.ticket = ticket; }
    public void setVerifier(String verifier) { this.verifier = verifier; }
    public void setOver14(Boolean over14) { this.over14 = over14; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
}
