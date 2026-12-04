package com.ua.bikeshop.web;

import com.ua.bikeshop.service.ReviewService;
import com.ua.bikeshop.web.dto.ReplyRequest;
import com.ua.bikeshop.web.dto.ReviewDto;
import com.ua.bikeshop.web.dto.ReviewRequest;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API відгуків (ГЗ 2/4; повний CRUD документів — ПЗ 2/6).
 *
 * ШАР: web. Відгуки — ПІД-РЕСУРС велосипеда, тому й шлях вкладений:
 * <pre>
 *   GET    /api/bikes/{id}/reviews                   → відгуки (найновіші спершу)
 *   GET    /api/bikes/{id}/reviews?replyAuthor=...   → лише ті, де відповідав цей автор
 *   GET    /api/bikes/{id}/reviews/{reviewId}        → один відгук
 *   POST   /api/bikes/{id}/reviews                   → додати (201)
 *   PUT    /api/bikes/{id}/reviews/{reviewId}        → змінити (200)
 *   DELETE /api/bikes/{id}/reviews/{reviewId}        → видалити (204)
 *   POST   /api/bikes/{id}/reviews/{reviewId}/replies → відповісти на відгук (201)
 * </pre>
 *
 * Чому id відгуку лишається у вкладеному шляху, а не виноситься в окремий
 * {@code /api/reviews/{id}}: так у самому маршруті видно, чий це відгук, і
 * сервіс має змогу перевірити приналежність документа велосипеду. Інакше за
 * одним лише id документа можна було б змінити чужий відгук.
 *
 * Окремий контролер, а не метод у {@link BikeController}, бо це інший ресурс
 * з іншим сховищем — і єдина відповідальність класу від цього тільки виграє.
 *
 * Помилки йдуть тим самим шляхом, що й усюди: {@code BikeNotFoundException} і
 * {@code ReviewNotFoundException} → 404, порушення {@code @Valid} (оцінка поза
 * 1..5, порожній текст) → 400 — усе через {@link GlobalExceptionHandler} з
 * єдиним форматом тіла.
 */
@RestController
@RequestMapping("/api/bikes/{bikeId}/reviews")
@Profile("!inmemory")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    public List<ReviewDto> list(@PathVariable Long bikeId,
                                @RequestParam(required = false) String replyAuthor) {
        return replyAuthor == null || replyAuthor.isBlank()
                ? reviewService.findByBike(bikeId)
                : reviewService.findByBikeAndReplyAuthor(bikeId, replyAuthor);
    }

    @GetMapping("/{reviewId}")
    public ReviewDto one(@PathVariable Long bikeId, @PathVariable String reviewId) {
        return reviewService.findOne(bikeId, reviewId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto add(@PathVariable Long bikeId, @Valid @RequestBody ReviewRequest request) {
        return reviewService.add(bikeId, request);
    }

    @PutMapping("/{reviewId}")
    public ReviewDto update(@PathVariable Long bikeId,
                            @PathVariable String reviewId,
                            @Valid @RequestBody ReviewRequest request) {
        return reviewService.update(bikeId, reviewId, request);
    }

    /** 204 без тіла — видаляти нема чого повертати. */
    @DeleteMapping("/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long bikeId, @PathVariable String reviewId) {
        reviewService.delete(bikeId, reviewId);
    }

    /** Відповідь дописується у вкладений масив відгуку; повертається весь відгук. */
    @PostMapping("/{reviewId}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto addReply(@PathVariable Long bikeId,
                              @PathVariable String reviewId,
                              @Valid @RequestBody ReplyRequest request) {
        return reviewService.addReply(bikeId, reviewId, request);
    }
}
