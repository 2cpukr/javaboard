package com.javaboard.controller.site;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** The place of a phone's bar a page belongs to (PhoneBar), by its address. */
class PhoneBarTest {

    @ParameterizedTest
    @CsvSource({"/,home", "/recent,home", "/popular,home", "/write,boards", "/boards/free,boards", "/boards/free/12,boards", "/notifications,notifications", "/messages/inbox,messages",
            "/my,my", "/my/points,my", "/login,login", "/search,''", "/myths,''", "/login-help,''"})
    void aPageBelongsToThePlaceItsAddressStartsWith(String path, String place) {
        assertThat(PhoneBar.here(new MockHttpServletRequest("GET", path))).isEqualTo(place);
        var under = new MockHttpServletRequest("GET", "/site" + path);
        under.setContextPath("/site");
        assertThat(PhoneBar.here(under)).isEqualTo(place);
    }
}
