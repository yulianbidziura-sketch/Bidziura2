package com.ua.bikeshop.repository;

import com.ua.bikeshop.domain.Bike;
import com.ua.bikeshop.repository.jpa.BikeJpaRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ПЗ 2/5 (самостійна): проблема N+1 на галереї фото — показана ЧИСЛОМ запитів
 * і прибрана через {@code @EntityGraph}.
 *
 * Чому вона тут узагалі можлива: галерея — це окрема таблиця
 * ({@code bike_images}), а поле {@code Bike.images} завантажується ліниво.
 * Тому перелік велосипедів дістається одним запитом («+1»), а щойно код
 * починає читати галерею кожного рядка — Hibernate довантажує її ОКРЕМИМ
 * запитом на кожен велосипед («N»). На 5 велосипедах це 6 звернень до бази
 * замість одного, на 100 — 101.
 *
 * Лічильник запитів беремо не з очей, а з самого Hibernate: {@link Statistics}
 * знає, скільки JDBC-операторів підготовлено. Увімкнути статистику можна прямо
 * тут, не чіпаючи конфігурацію застосунку.
 *
 * Той самий дослід у ЛОГАХ SQL (видно 1 запит по bikes і далі пачку однакових
 * запитів по bike_images) наведено в requests.md, розділ 23.
 */
class GalleryNPlusOneTest extends AbstractDataJpaTest {

    /** Скільки велосипедів кладемо в дослід — стільки ж буде зайвих запитів. */
    private static final int BIKES = 5;

    @Autowired
    private BikeJpaRepository repository;

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void prepareCatalogAndStatistics() {
        repository.deleteAll();              // прибрати стартовий каталог міграцій
        for (int i = 1; i <= BIKES; i++) {
            repository.save(bike("Trail " + i));
        }
        entities.flush();

        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
    }

    @Test
    @DisplayName("без @EntityGraph: перелік із галереями = 1 + N запитів")
    void lazyGallery_causesOnePlusNQueries() {
        long queries = countQueriesOf(repository::findAll);

        // 1 запит на перелік + по одному на галерею кожного велосипеда
        assertThat(queries).isEqualTo(1 + BIKES);
    }

    @Test
    @DisplayName("з @EntityGraph: той самий перелік із галереями = 1 запит")
    void entityGraph_loadsGalleriesInSingleQuery() {
        long queries = countQueriesOf(repository::findAllWithImages);

        // галереї прийшли тим самим запитом (LEFT JOIN на bike_images)
        assertThat(queries).isEqualTo(1);
    }

    @Test
    @DisplayName("обидва способи дають однакові дані — відрізняється лише кількість запитів")
    void bothWaysReturnTheSameData() {
        entities.clear();
        List<String> lazy = repository.findAll().stream()
                .map(bike -> bike.getModel() + bike.getImages())
                .sorted()
                .toList();

        entities.clear();
        List<String> fetched = repository.findAllWithImages().stream()
                .map(bike -> bike.getModel() + bike.getImages())
                .sorted()
                .toList();

        assertThat(fetched).hasSize(BIKES).isEqualTo(lazy);
    }

    /**
     * Виконує читання переліку й ЧИТАЄ галерею кожного велосипеда, повертаючи
     * кількість запитів, які на це пішли.
     *
     * {@code entities.clear()} перед дослідом обов'язковий: без нього об'єкти
     * лишилися б у контексті персистентності поточної транзакції, Hibernate
     * віддав би їх із пам'яті й жодного запиту не зробив би — дослід показав би
     * нуль замість справжньої картини.
     */
    private long countQueriesOf(java.util.function.Supplier<List<Bike>> listing) {
        entities.clear();
        statistics.clear();

        List<Bike> bikes = listing.get();
        // саме це читання й породжує N додаткових запитів у лінивому випадку
        bikes.forEach(bike -> bike.getImages().size());

        assertThat(bikes).hasSize(BIKES);
        return statistics.getPrepareStatementCount();
    }

    private static Bike bike(String model) {
        Bike bike = new Bike();
        bike.setModel(model);
        bike.setBrand("Ridex");
        bike.setType("Гірський");
        bike.setColor("Чорний");
        bike.setPrice(new BigDecimal("31900.00"));
        bike.setImages(List.of("/images/bike-trail.svg", "/images/bike-trail-2.svg"));
        return bike;
    }
}
