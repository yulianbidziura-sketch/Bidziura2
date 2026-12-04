package com.ua.bikeshop.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Вхідні дані для відповіді на відгук (ПЗ 2/6).
 *
 * ШАР: web/dto. Як і {@code ReviewRequest}, не містить дати: час ставить сервер.
 * Перевірки ті самі й працюють так само — порушення дає 400 через
 * {@code GlobalExceptionHandler}.
 */
public record ReplyRequest(
        @NotBlank(message = "ім'я автора обов'язкове")
        String author,

        @NotBlank(message = "текст відповіді обов'язковий")
        String text
) {
}
