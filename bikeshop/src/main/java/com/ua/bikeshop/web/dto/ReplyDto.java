package com.ua.bikeshop.web.dto;

import java.time.Instant;

/**
 * Відповідь на відгук у відповіді API (ПЗ 2/6).
 *
 * ШАР: web/dto. Вкладений піддокумент теж віддається окремим DTO, а не доменним
 * {@code Reply} — назовні не має «протікати» внутрішня модель, навіть вкладена.
 */
public record ReplyDto(
        String author,
        String text,
        Instant createdAt
) {
}
