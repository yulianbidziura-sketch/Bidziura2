package com.ua.bikeshop.exception;

/**
 * Відгуку з таким id немає — або він не належить цьому велосипеду (ПЗ 2/6).
 *
 * ШАР: exception. Другий випадок не менш важливий за перший: відгуки лежать у
 * спільній колекції {@code reviews}, тож за самим лише id документа можна було б
 * відредагувати чи видалити відгук, прив'язаний до іншого велосипеда. Сервіс
 * звіряє {@code bikeId} документа зі шляхом запиту й на розбіжність віддає те
 * саме 404, що й на неіснуючий id.
 */
public class ReviewNotFoundException extends NotFoundException {

    public ReviewNotFoundException(String id) {
        super("Відгук з id=" + id + " не знайдено");
    }
}
