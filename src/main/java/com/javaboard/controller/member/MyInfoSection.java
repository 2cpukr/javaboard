package com.javaboard.controller.member;

import org.springframework.ui.Model;

/**
 * What a row of 내 정보 ({@code templates/my/info.html}) needs beyond the account itself: a new row that is changed in place
 * is a new bean that puts its form or its choices into the model ({@link MyInfoPage} calls every one).
 */
public interface MyInfoSection {

    void show(Long userId, Model model);
}
