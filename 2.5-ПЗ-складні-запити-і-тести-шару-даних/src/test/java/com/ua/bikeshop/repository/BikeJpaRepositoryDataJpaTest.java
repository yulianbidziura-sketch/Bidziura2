package com.ua.bikeshop.repository;

import com.ua.bikeshop.domain.Bike;
import com.ua.bikeshop.repository.jpa.BikeJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Зрізовий тест ЗАПИТІВ репозиторію проти справжнього PostgreSQL (ПЗ 2/5).
 *
 * Перевіряється те, що неможливо перевірити без бази: як ріжеться сторінка, як
 * діє {@code ?sort=}, що повнотекстовий пошук знаходить за СЛОВОМ (а не за
 * підрядком), що кілька слів звужують результат і що {@code ts_rank} справді
 * піднімає релевантніший запис вище. Жодного контролера й сервісу тут немає —
 * це рівень SQL.
 *
 * Кожен тест готує СВОЇ дані: {@link #clearCatalog()} прибирає стартовий
 * каталог із міграцій, тому числа в перевірках (скільки знайдено, скільки
 * сторінок) залежать тільки від самого тесту. Транзакцію {@code @DataJpaTest}
 * відкочує після кожного тесту, тож стартовий каталог лишається цілим.
 */
class BikeJpaRepositoryDataJpaTest extends AbstractDataJpaTest {

    @Autowired
    private BikeJpaRepository repository;

    /**
     * Робота з сутностями в зрізовому тесті: {@code persist}, {@code flush},
     * {@code clear}. Потрібен, щоб скидати написане в базу (інакше тригер
     * {@code search_vector} ще не відпрацював) і відривати об'єкти від сесії.
     */
    @Autowired
    private TestEntityManager entities;

    @BeforeEach
    void clearCatalog() {
        repository.deleteAll();            // прибрати 26 стартових велосипедів міграцій
        entities.flush();
    }

    @Test
    @DisplayName("сторінка: віддає запитаний розмір і правильні метадані")
    void page_returnsRequestedSizeAndMetadata() {
        for (int i = 1; i <= 25; i++) {
            repository.save(bike("Trail " + i, "Гірський", "Чорний", "20000.00", null));
        }
        entities.flush();

        Page<Bike> first = repository.searchPage(null, null, PageRequest.of(0, 10, Sort.by("id")));

        assertThat(first.getContent()).hasSize(10);        // у сторінці — рівно size
        assertThat(first.getTotalElements()).isEqualTo(25); // усього записів (окремий count-запит)
        assertThat(first.getTotalPages()).isEqualTo(3);     // 10 + 10 + 5
        assertThat(first.getNumber()).isZero();
        assertThat(first.isFirst()).isTrue();

        Page<Bike> last = repository.searchPage(null, null, PageRequest.of(2, 10, Sort.by("id")));
        assertThat(last.getContent()).hasSize(5);           // остача
        assertThat(last.isLast()).isTrue();
        // друга сторінка не повторює першу
        assertThat(last.getContent()).extracting(Bike::getId)
                .doesNotContainAnyElementsOf(first.getContent().stream().map(Bike::getId).toList());
    }

    @Test
    @DisplayName("сторінка: порядок задає Pageable (?sort=price,desc)")
    void page_appliesSortFromPageable() {
        repository.save(bike("Trail 29 Pro", "Гірський", "Чорний", "41900.00", null));
        repository.save(bike("Road Carbon 2", "Шосейний", "Чорний", "86500.00", null));
        repository.save(bike("City Comfort 7", "Міський", "Білий", "15400.00", null));
        entities.flush();

        Page<Bike> desc = repository.searchPage(null, null,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "price")));

        assertThat(desc.getContent()).extracting(Bike::getModel)
                .containsExactly("Road Carbon 2", "Trail 29 Pro", "City Comfort 7");

        Page<Bike> asc = repository.searchPage(null, null,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "price")));

        assertThat(asc.getContent()).extracting(Bike::getModel)
                .containsExactly("City Comfort 7", "Trail 29 Pro", "Road Carbon 2");
    }

    @Test
    @DisplayName("FTS: знаходить за СЛОВОМ, але не за підрядком слова")
    void searchFullText_findsByWordNotBySubstring() {
        repository.save(bike("Gravel One", "Гравійний", "Сірий", "38200.00",
                "Універсальний гравійний велосипед для довгих виїздів"));
        repository.save(bike("Trail 29 Pro", "Гірський", "Чорний", "41900.00",
                "Гірський велосипед на алюмінієвій рамі"));
        entities.flush();   // тригер БД перерахує search_vector саме на flush

        // ціле слово — знаходить
        assertThat(repository.searchFullText("гравійний"))
                .extracting(Bike::getModel).containsExactly("Gravel One");

        // те саме слово в іншому регістрі — знаходить (конфігурація 'simple' зводить до нижнього)
        assertThat(repository.searchFullText("ГРАВІЙНИЙ"))
                .extracting(Bike::getModel).containsExactly("Gravel One");

        // ПІДРЯДОК слова — не знаходить: FTS порівнює лексеми, а не шукає «%...%», як LIKE
        assertThat(repository.searchFullText("равійн")).isEmpty();
        assertThat(repository.searchFullText("рам")).isEmpty();
    }

    @Test
    @DisplayName("FTS: кілька слів звужують результат (між ними логічне «І»)")
    void searchFullText_multipleWordsNarrowResult() {
        repository.save(bike("Gravel One", "Гравійний", "Сірий", "38200.00",
                "Гравійний велосипед на алюмінієвій рамі"));
        repository.save(bike("Gravel Carbon X", "Гравійний", "Чорний", "74300.00",
                "Гравійний велосипед на карбоновій рамі"));
        entities.flush();

        assertThat(repository.searchFullText("гравійний")).hasSize(2);
        assertThat(repository.searchFullText("гравійний карбоновій"))
                .extracting(Bike::getModel).containsExactly("Gravel Carbon X");
        // слова можна подати в будь-якому порядку — результат той самий
        assertThat(repository.searchFullText("карбоновій гравійний"))
                .extracting(Bike::getModel).containsExactly("Gravel Carbon X");
    }

    @Test
    @DisplayName("FTS: ts_rank піднімає релевантніший запис на першу позицію")
    void searchFullText_ranksMoreRelevantFirst() {
        // у першого слово «гравійний» зустрічається ТРИЧІ (тип, модель, опис),
        // у другого — лише раз (тип). Збережені навмисно в такому порядку, щоб
        // сортування за id дало зворотний результат — тоді видно, що порядок
        // визначає саме ts_rank, а не послідовність вставки.
        Bike less = repository.save(bike("Backroad 650", "Гравійний", "Синій", "45100.00",
                "Велосипед для подорожей"));
        Bike more = repository.save(bike("Гравійний Expert", "Гравійний", "Чорний", "52700.00",
                "Гравійний велосипед для гонок по гравію"));
        entities.flush();

        List<Bike> found = repository.searchFullText("гравійний");

        assertThat(found).extracting(Bike::getId).containsExactly(more.getId(), less.getId());
        assertThat(found.getFirst().getModel()).isEqualTo("Гравійний Expert");
    }

    @Test
    @DisplayName("фільтр похідним методом: findByTypeIgnoreCase")
    void derivedQuery_filtersByTypeIgnoringCase() {
        repository.save(bike("Trail 29 Pro", "Гірський", "Чорний", "41900.00", null));
        repository.save(bike("Trail 27 Sport", "Гірський", "Сірий", "28700.00", null));
        repository.save(bike("Road Carbon 2", "Шосейний", "Чорний", "86500.00", null));
        entities.flush();

        assertThat(repository.findByTypeIgnoreCase("гірський")).hasSize(2);
        assertThat(repository.findByTypeIgnoreCase("ШОСЕЙНИЙ"))
                .extracting(Bike::getModel).containsExactly("Road Carbon 2");
        assertThat(repository.findByTypeIgnoreCase("Фетбайк")).isEmpty();
    }

    /** Велосипед із мінімально потрібним набором полів (решта — необов'язкові). */
    private static Bike bike(String model, String type, String color, String price,
                             String description) {
        Bike bike = new Bike();
        bike.setModel(model);
        bike.setBrand("Ridex");
        bike.setType(type);
        bike.setColor(color);
        bike.setPrice(new BigDecimal(price));
        bike.setDescription(description);
        bike.setImages(List.of());
        return bike;
    }
}
