package com.javaboard.dto.adcheck;

/**
 * What one AI made of a tried post.
 *
 * @param ai      its id
 * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
 * @param title   "광고로 의심됨" or "광고 아님"
 * @param summary why it takes it for an advertisement
 * @param failure why there is no answer; {@code null} when there is
 */
public record AdCheckTry(String ai, String seconds, String title, String summary, String failure) {
}
