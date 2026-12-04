package com.ua.bikeshop.repository.mongo;

import com.ua.bikeshop.domain.Reply;
import com.ua.bikeshop.domain.Review;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЗРІЗОВИЙ тест шару даних MongoDB проти справжнього Mongo у контейнері (ПЗ 2/6).
 *
 * Чим відрізняється від {@code ReviewApiIntegrationTest}: той піднімає весь
 * застосунок і перевіряє API, а тут потрібен лише документний шар, тому беремо
 * {@link DataMongoTest} — він піднімає вузький контекст (перетворювачі,
 * {@code MongoTemplate} і бíни репозиторіїв Mongo) без контролерів, сервісів і
 * без PostgreSQL узагалі. Та сама ідея, що й {@code @DataJpaTest} у ПЗ 2/5,
 * тільки для другого сховища.
 *
 * Контейнер свій і статичний — один на весь клас; адреса підставляється через
 * {@link DynamicPropertySource}, бо порт у контейнера випадковий.
 *
 * ⚠️ На відміну від {@code @DataJpaTest}, {@link DataMongoTest} транзакцію не
 * відкочує (у Mongo їх для одного документа й немає), тому стан між тестами
 * чистить {@code @BeforeEach}. Автономію перевірено прогоном з випадковим
 * порядком методів — звідси {@code @TestMethodOrder}.
 */
@DataMongoTest
@TestMethodOrder(MethodOrderer.Random.class)
class ReviewRepositoryMongoTest {

    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    static {
        MONGO.start();
    }

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @Autowired
    private ReviewRepository reviews;

    @BeforeEach
    void clearCollection() {
        reviews.deleteAll();
    }

    @Test
    void save_assignsIdAndStoresDocument() {
        Review saved = reviews.save(review(1L, "Олег", 5, "Тримає стежку"));

        assertThat(saved.getId()).isNotBlank();           // _id призначила Mongo
        assertThat(reviews.findById(saved.getId())).isPresent();
        assertThat(reviews.count()).isEqualTo(1);
    }

    @Test
    void save_withExistingIdReplacesDocument() {
        Review saved = reviews.save(review(1L, "Олег", 5, "Перша редакція"));

        saved.setText("Друга редакція");
        saved.setRating(4);
        saved.setUpdatedAt(Instant.now());
        reviews.save(saved);

        assertThat(reviews.count()).isEqualTo(1);          // не другий документ, а заміна
        Review reloaded = reviews.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getText()).isEqualTo("Друга редакція");
        assertThat(reloaded.getRating()).isEqualTo(4);
        assertThat(reloaded.getUpdatedAt()).isNotNull();
    }

    @Test
    void delete_removesOnlyThatDocument() {
        Review first = reviews.save(review(1L, "Олег", 5, "Перший"));
        reviews.save(review(1L, "Ірина", 4, "Другий"));

        reviews.deleteById(first.getId());

        assertThat(reviews.existsById(first.getId())).isFalse();
        assertThat(reviews.countByBikeId(1L)).isEqualTo(1);
    }

    @Test
    void derivedQuery_returnsOnlyOwnBikeNewestFirst() {
        Instant now = Instant.now();
        reviews.save(review(1L, "Олег", 5, "Старий", now.minus(2, ChronoUnit.HOURS)));
        reviews.save(review(1L, "Ірина", 4, "Новий", now));
        reviews.save(review(2L, "Петро", 3, "Про інший велосипед", now));

        List<Review> found = reviews.findByBikeIdOrderByCreatedAtDescIdDesc(1L);

        assertThat(found).hasSize(2);
        assertThat(found.get(0).getText()).isEqualTo("Новий");
        assertThat(found.get(1).getText()).isEqualTo("Старий");
    }

    @Test
    void nestedReplies_areStoredInsideTheSameDocument() {
        Review review = review(1L, "Олег", 5, "Тримає стежку");
        review.addReply(new Reply("VeloUA", "Дякуємо!", Instant.now()));
        review.addReply(new Reply("Ірина", "Підтверджую", Instant.now()));
        String id = reviews.save(review).getId();

        Optional<Review> reloaded = reviews.findById(id);

        assertThat(reloaded).isPresent();
        // жодної другої колекції: обидві відповіді прочиталися разом з відгуком
        assertThat(reloaded.get().getReplies()).hasSize(2);
        assertThat(reloaded.get().getReplies().get(0).getAuthor()).isEqualTo("VeloUA");
        assertThat(reviews.count()).isEqualTo(1);
    }

    @Test
    void derivedQueryByNestedField_findsReviewsAnsweredByAuthor() {
        Review answered = review(1L, "Олег", 5, "Із відповіддю магазину");
        answered.addReply(new Reply("VeloUA", "Дякуємо за відгук!", Instant.now()));
        reviews.save(answered);
        reviews.save(review(1L, "Ірина", 4, "Без відповіді"));

        List<Review> found =
                reviews.findByBikeIdAndRepliesAuthorIgnoreCaseOrderByCreatedAtDescIdDesc(1L, "veloua");

        assertThat(found).hasSize(1);                       // регістр не має значення
        assertThat(found.get(0).getText()).isEqualTo("Із відповіддю магазину");
    }

    @Test
    void documentsOfOneCollectionMayHaveDifferentShape() {
        // схеми немає: у першого відгуку є updatedAt і відповідь, у другого їх просто немає
        Review edited = review(1L, "Олег", 5, "Редагований");
        edited.setUpdatedAt(Instant.now());
        edited.addReply(new Reply("VeloUA", "Дякуємо!", Instant.now()));
        reviews.save(edited);
        Review plain = reviews.save(review(1L, "Ірина", 4, "Звичайний"));

        assertThat(reviews.findById(plain.getId()).orElseThrow().getUpdatedAt()).isNull();
        assertThat(reviews.findById(plain.getId()).orElseThrow().getReplies()).isEmpty();
        assertThat(reviews.countByBikeId(1L)).isEqualTo(2);
    }

    private static Review review(Long bikeId, String author, int rating, String text) {
        return review(bikeId, author, rating, text, Instant.now());
    }

    private static Review review(Long bikeId, String author, int rating, String text, Instant createdAt) {
        return new Review(null, bikeId, author, rating, text, createdAt);
    }
}
