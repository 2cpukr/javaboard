package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Security: guessing at a visitor's 상담 문의 ("보낸 문의" 찾기). */
class GuestInquiryGuessSecurityTest {

    @Test
    void aContactThatNeverAskedTakesAsLongAsAWrongPassword() {
        var articles = mock(ArticleRepository.class);
        var passwords = mock(PasswordEncoder.class);
        var board = mock(Board.class);
        when(board.getId()).thenReturn(1L);
        when(articles.findVisitorPostIds(eq(1L), eq("01000000000"), eq(true), any())).thenReturn(List.of());
        when(passwords.encode(any())).thenReturn("unused-hash");
        var mine = new GuestInquiryMine(null, articles, null, null, null, null, passwords, null);

        assertThat(mine.find(board, "010-0000-0000", "guess")).isEmpty();
        verify(passwords).matches("guess", "unused-hash");
    }

    /** Writing the same number another way must not give another set of tries. */
    @Test
    void oneContactIsOneHoweverItIsWritten() {
        assertThat(GuestContact.of("010-1234-5678")).isEqualTo(GuestContact.of(" 010 1234 5678 "))
                .isEqualTo(new GuestContact("01012345678", true));
        assertThat(GuestContact.of("Lock-Test@Example.com")).isEqualTo(new GuestContact("lock-test@example.com", false));
        assertThat(GuestContact.of(null).isEmpty()).isTrue();
    }

    @Test
    void aShortPasswordThatIsEasyToTryIsRefused() {
        assertThatThrownBy(() -> GuestInquiryMine.checked("1234567")).isInstanceOf(BusinessException.class);
        assertThat(GuestInquiryMine.checked("12345678")).isEqualTo("12345678");
    }
}
