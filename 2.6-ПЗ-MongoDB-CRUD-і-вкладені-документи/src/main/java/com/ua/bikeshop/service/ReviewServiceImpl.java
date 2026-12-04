package com.ua.bikeshop.service;

import com.ua.bikeshop.domain.Reply;
import com.ua.bikeshop.domain.Review;
import com.ua.bikeshop.exception.BikeNotFoundException;
import com.ua.bikeshop.exception.ReviewNotFoundException;
import com.ua.bikeshop.repository.BikeRepository;
import com.ua.bikeshop.repository.mongo.ReviewRepository;
import com.ua.bikeshop.web.dto.ReplyDto;
import com.ua.bikeshop.web.dto.ReplyRequest;
import com.ua.bikeshop.web.dto.ReviewDto;
import com.ua.bikeshop.web.dto.ReviewRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Реалізація {@link ReviewService} (ГЗ 2/4; повний CRUD документів — ПЗ 2/6).
 *
 * ШАР: service. Тут сходяться ДВА сховища: велосипеди в PostgreSQL
 * ({@link BikeRepository}) і відгуки в MongoDB ({@link ReviewRepository}).
 *
 * Головне місце всього заняття — перевірка перед роботою з документом. Зв'язок
 * між базами не підкріплений зовнішнім ключем: Mongo не знає про таблицю
 * {@code bikes} і прийняла б відгук із будь-яким {@code bikeId}. Тому
 * узгодженість тримає застосунок: немає велосипеда — {@code BikeNotFoundException}
 * і 404, а відгук не створюється.
 *
 * ПЗ 2/6 додав до цього другу перевірку — ПРИНАЛЕЖНІСТЬ. Усі відгуки лежать в
 * одній колекції, тому за самим лише id документа можна було б змінити чи
 * видалити чужий відгук, звернувшись «не через свій» велосипед. Тому кожна
 * операція над конкретним відгуком звіряє {@code bikeId} документа зі шляхом
 * запиту: інакше — те саме 404.
 *
 * Транзакції тут не потрібні: кожна операція стосується ОДНОГО документа, а
 * запис одного документа в MongoDB атомарний сам собою — зокрема й тоді, коли
 * у відгук дописується вкладена відповідь.
 */
@Service
@Profile("!inmemory")
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviews;
    private final BikeRepository bikes;

    public ReviewServiceImpl(ReviewRepository reviews, BikeRepository bikes) {
        this.reviews = reviews;
        this.bikes = bikes;
    }

    @Override
    public List<ReviewDto> findByBike(Long bikeId) {
        requireBike(bikeId);
        return reviews.findByBikeIdOrderByCreatedAtDescIdDesc(bikeId).stream()
                .map(ReviewServiceImpl::toDto)
                .toList();
    }

    @Override
    public List<ReviewDto> findByBikeAndReplyAuthor(Long bikeId, String replyAuthor) {
        requireBike(bikeId);
        return reviews
                .findByBikeIdAndRepliesAuthorIgnoreCaseOrderByCreatedAtDescIdDesc(bikeId, replyAuthor.trim())
                .stream()
                .map(ReviewServiceImpl::toDto)
                .toList();
    }

    @Override
    public ReviewDto findOne(Long bikeId, String reviewId) {
        return toDto(requireReview(bikeId, reviewId));
    }

    @Override
    public ReviewDto add(Long bikeId, ReviewRequest request) {
        requireBike(bikeId);
        Review review = new Review(
                null,                       // id призначить Mongo
                bikeId,
                request.author().trim(),
                request.rating(),
                request.text().trim(),
                Instant.now());             // час ставить сервер, а не клієнт
        return toDto(reviews.save(review));
    }

    @Override
    public ReviewDto update(Long bikeId, String reviewId, ReviewRequest request) {
        Review review = requireReview(bikeId, reviewId);
        review.setAuthor(request.author().trim());
        review.setRating(request.rating());
        review.setText(request.text().trim());
        // час створення не чіпаємо — у відгуку з'являється друге поле; у документі
        // без схеми це просто новий ключ, а не міграція таблиці
        review.setUpdatedAt(Instant.now());
        return toDto(reviews.save(review));     // save по наявному _id = заміна документа
    }

    @Override
    public void delete(Long bikeId, String reviewId) {
        Review review = requireReview(bikeId, reviewId);
        reviews.delete(review);
    }

    @Override
    public ReviewDto addReply(Long bikeId, String reviewId, ReplyRequest request) {
        Review review = requireReview(bikeId, reviewId);
        review.addReply(new Reply(request.author().trim(), request.text().trim(), Instant.now()));
        // відповідь зберігається разом із відгуком — одним записом одного документа
        return toDto(reviews.save(review));
    }

    /** Відгук можна читати й писати лише для велосипеда, який справді існує. */
    private void requireBike(Long bikeId) {
        if (bikes.findById(bikeId).isEmpty()) {
            throw new BikeNotFoundException(bikeId);
        }
    }

    /**
     * Знаходить відгук і перевіряє, що він належить саме цьому велосипеду.
     * Спершу перевіряється велосипед — щоб звернення до неіснуючого велосипеда
     * давало зрозуміле «велосипеда немає», а не «відгуку немає».
     */
    private Review requireReview(Long bikeId, String reviewId) {
        requireBike(bikeId);
        Review review = reviews.findById(reviewId)
                .orElseThrow(() -> new ReviewNotFoundException(reviewId));
        if (!bikeId.equals(review.getBikeId())) {
            throw new ReviewNotFoundException(reviewId);
        }
        return review;
    }

    private static ReviewDto toDto(Review review) {
        List<ReplyDto> replies = review.getReplies() == null ? List.of()
                : review.getReplies().stream()
                        .map(reply -> new ReplyDto(reply.getAuthor(), reply.getText(), reply.getCreatedAt()))
                        .toList();
        return new ReviewDto(
                review.getId(),
                review.getBikeId(),
                review.getAuthor(),
                review.getRating(),
                review.getText(),
                review.getCreatedAt(),
                review.getUpdatedAt(),
                replies);
    }
}
