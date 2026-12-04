package com.ua.bikeshop.exception;

/**
 * Спільний предок помилок «такого ресурсу немає» (ПЗ 2/6).
 *
 * ШАР: exception. До ПЗ 2/6 ресурс був один — велосипед, тож
 * {@code GlobalExceptionHandler} ловив конкретний {@link BikeNotFoundException}.
 * Коли з'явився другий ресурс (відгук у MongoDB), дублювати обробник не хочеться:
 * тепер обидві помилки успадковують цей клас, а обробник ловить саме його —
 * і тіло відповіді 404 лишається єдиним для всього API.
 */
public abstract class NotFoundException extends RuntimeException {

    protected NotFoundException(String message) {
        super(message);
    }
}
