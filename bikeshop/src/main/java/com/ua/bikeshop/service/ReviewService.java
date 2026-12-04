package com.ua.bikeshop.service;

import com.ua.bikeshop.web.dto.ReplyRequest;
import com.ua.bikeshop.web.dto.ReviewDto;
import com.ua.bikeshop.web.dto.ReviewRequest;

import java.util.List;

/**
 * Контракт сервісу відгуків (ГЗ 2/4, повний CRUD — ПЗ 2/6).
 *
 * ШАР: service (абстракція) — так само, як {@code BikeService}: контролер
 * залежить від інтерфейсу, а в тестах веб-шару замість нього стає мок.
 *
 * ПЗ 2/6: до читання й додавання додані зміна, видалення, читання одного
 * документа, пошук за ВКЛАДЕНИМ полем і додавання вкладеної відповіді — разом
 * це повний CRUD документної колекції.
 */
public interface ReviewService {

    /** Відгуки про велосипед, найновіші спершу; 404, якщо велосипеда немає. */
    List<ReviewDto> findByBike(Long bikeId);

    /** Відгуки про велосипед, у яких відповідав названий автор (запит за вкладеним полем). */
    List<ReviewDto> findByBikeAndReplyAuthor(Long bikeId, String replyAuthor);

    /** Один відгук; 404, якщо велосипеда немає або відгук належить іншому велосипеду. */
    ReviewDto findOne(Long bikeId, String reviewId);

    /** Додає відгук; 404, якщо велосипеда з таким id немає. */
    ReviewDto add(Long bikeId, ReviewRequest request);

    /** Замінює текст, автора й оцінку відгуку; проставляє час редагування. */
    ReviewDto update(Long bikeId, String reviewId, ReviewRequest request);

    /** Видаляє відгук; 404, якщо його немає або він не цього велосипеда. */
    void delete(Long bikeId, String reviewId);

    /** Додає відповідь у вкладений масив відгуку й повертає оновлений відгук. */
    ReviewDto addReply(Long bikeId, String reviewId, ReplyRequest request);
}
