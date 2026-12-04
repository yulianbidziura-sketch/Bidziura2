package com.ua.bikeshop.repository;

import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * База для ЗРІЗОВИХ тестів шару репозиторію проти справжнього PostgreSQL (ПЗ 2/5).
 *
 * Чим це відрізняється від {@code AbstractIntegrationTest}, що вже є в проєкті:
 * той піднімає ВЕСЬ застосунок ({@code @SpringBootTest}) — контролери, сервіси,
 * Mongo; тут же потрібен лише шар доступу до даних, тому беремо
 * {@link DataJpaTest}. Він піднімає вузький контекст: DataSource, Hibernate,
 * Liquibase і бíни репозиторіїв Spring Data — і нічого більше (контролери й
 * сервіси в такий контекст не потрапляють). Прогін виходить швидший, а помилка
 * в тесті вказує саме на запит, а не на будь-який шар вище.
 *
 * {@code @AutoConfigureTestDatabase(replace = NONE)} — ключова тут анотація:
 * ТИПОВО {@link DataJpaTest} підміняє налаштований DataSource вбудованою базою
 * в пам'яті (H2), і тоді перевірялися б запити, яких у роботі не буде:
 * нативний SQL із {@code tsvector}, {@code @@}, {@code ts_rank} і GIN-індексом
 * H2 просто не розуміє. {@code replace = NONE} забороняє підміну — працюємо з
 * тим DataSource, що прийшов із Testcontainers, тобто зі справжнім PostgreSQL
 * того самого образу, що в {@code docker-compose.yml}.
 *
 * Контейнер один на весь прогін (статичний): підняття БД — найдорожча частина.
 * Схему в ньому створює Liquibase — ті самі міграції, що й у робочому застосунку.
 *
 * Тести АВТОНОМНІ подвійно: {@link DataJpaTest} сам обертає кожен тест у
 * транзакцію й відкочує її наприкінці, а крім того кожен тест сам готує свої
 * дані. Через відкат навіть очищення таблиці на початку тесту не руйнує
 * стартовий каталог із міграцій — після тесту він на місці.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
abstract class AbstractDataJpaTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
