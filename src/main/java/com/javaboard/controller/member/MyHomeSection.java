package com.javaboard.controller.member;

import org.springframework.ui.Model;

/**
 * One card of 마이페이지 ({@code templates/my/home.html}) beyond the account summary: a new card is a new bean that
 * puts what its part of the page needs into the model ({@link MyPageController} calls every one).
 */
public interface MyHomeSection {

    void show(Long userId, Model model);
}
