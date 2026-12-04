package com.ua.bikeshop.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * Відгук у відповіді API (ГЗ 2/4).
 *
 * ШАР: web/dto. Назовні йде DTO, а не документ {@code Review} — з тієї самої
 * причини, що й з велосипедами: контракт API не має повторювати внутрішню
 * модель. Зокрема, ідентифікатор документа Mongo віддається як звичайний рядок.
 *
 * ПЗ 2/6: додано {@code updatedAt} (у нередагованого відгуку — {@code null}) і
 * вкладений перелік {@code replies} — він приходить разом з відгуком, бо так і
 * зберігається в документі, одним читанням.
 */
public record ReviewDto(
        String id,
        Long bikeId,
        String author,
        int rating,
        String text,
        Instant createdAt,
        Instant updatedAt,
        List<ReplyDto> replies
) {
}
