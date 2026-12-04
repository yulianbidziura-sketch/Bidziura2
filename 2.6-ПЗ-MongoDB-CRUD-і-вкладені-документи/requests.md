# Приклади запитів — VeloUA (CRUD, пагінація, пошук, відгуки, вивантаження; заняття 1/2 … ПЗ 2/5)

Підняти бази й застосунок:

```bash
docker compose up -d          # PostgreSQL 16 (5432) і MongoDB 7 (27017)
./mvnw spring-boot:run        # порт 8080; міграції Liquibase виконаються самі
```

Доступні всі операції CRUD: перелік, фільтри, один велосипед, створення,
оновлення, видалення. **ПЗ 1/3** додало поле `color` і другий фільтр
`?color=`, який працює і сам по собі, і разом із `?type=`. **ПЗ 2/3** додало
сторінковий перелік, SQL-view і збережену функцію (розділи 10–14), а дані
переїхали з пам'яті в PostgreSQL — тепер вони переживають перезапуск. **ГЗ 2/4**
додало повнотекстовий пошук (розділ 19) і відгуки в MongoDB (розділ 20).

---

## 1. Перелік велосипедів (картки)

```bash
curl http://localhost:8080/api/bikes
```

Очікувана відповідь (скорочено):
```json
[
  { "id": 1, "model": "Trail 29 Pro", "brand": "Ridex", "type": "Гірський", "price": 41900.00, "imageUrl": "/images/bike-trail.svg" },
  { "id": 2, "model": "Road Carbon 2", "brand": "Velora", "type": "Шосейний", "price": 86500.00, "imageUrl": "/images/bike-road.svg" }
]
```

---

## 2. Перелік із фільтром за типом

```bash
curl -G --data-urlencode "type=Гірський" http://localhost:8080/api/bikes
```

Те саме з уже закодованим значенням (якщо зручніше одним рядком):

```bash
curl "http://localhost:8080/api/bikes?type=%D0%93%D1%96%D1%80%D1%81%D1%8C%D0%BA%D0%B8%D0%B9"
```

Поверне лише велосипеди цього типу. Доступні типи у стартових даних:
`Гірський`, `Шосейний`, `Міський`, `Гравійний`, `Підлітковий`.
Фільтр нечутливий до регістру, порожнє значення означає «усі».

> ⚠️ Кирилицю в рядку запиту треба **кодувати у percent-encoding**: за RFC 7230/3986
> у request target дозволені лише ASCII-символи, і якщо вставити кирилицю як є
> (`curl "...?type=Гірський"`), Tomcat відхилить запит зі статусом **400** ще до
> контролера: *Invalid character found in the request target*. Ключ `-G
> --data-urlencode` змушує curl закодувати значення самостійно; браузер,
> HTTP-клієнт IntelliJ і fetch у JavaScript роблять це автоматично.

---

## 2a. Перелік із фільтром за кольором (ПЗ 1/3)

```bash
curl -G --data-urlencode "color=Чорний" http://localhost:8080/api/bikes
```

Кольори у стартових даних: `Чорний`, `Червоний`, `Бірюзовий`, `Пісочний`, `Синій`.

## 2b. Обидва фільтри разом

```bash
curl -G --data-urlencode "type=Гірський" --data-urlencode "color=Чорний" \
  http://localhost:8080/api/bikes
```

Критерії складаються: повернуться велосипеди, у яких збігається і тип, і колір.
Якщо такого поєднання немає — порожній масив `[]` зі статусом 200 (це не помилка:
ресурс-колекція існує, просто порожня).

---

## 3. Один велосипед з деталями

```bash
curl http://localhost:8080/api/bikes/1
```

```json
{
  "id": 1,
  "model": "Trail 29 Pro",
  "brand": "Ridex",
  "type": "Гірський",
  "price": 41900.00,
  "frameMaterial": "Алюміній",
  "frameSize": "L",
  "wheelSize": 29.0,
  "gears": 12,
  "weightKg": 13.40,
  "year": 2024,
  "imageUrl": "/images/bike-trail.svg",
  "images": ["/images/bike-trail.svg", "/images/bike-trail-2.svg"],
  "description": "Гірський велосипед на алюмінієвій рамі ...",
  "inStock": 6,
  "color": "Чорний"
}
```

---

## 4. Створити велосипед (POST → 201 Created)

```bash
curl -i -X POST http://localhost:8080/api/bikes \
  -H "Content-Type: application/json" \
  -d '{
    "model": "Enduro 29",
    "brand": "Ridex",
    "type": "Гірський",
    "price": 52000.00,
    "frameMaterial": "Алюміній",
    "frameSize": "M",
    "wheelSize": 29.0,
    "gears": 12,
    "weightKg": 14.10,
    "year": 2025,
    "imageUrl": "/images/bike-trail.svg",
    "images": ["/images/bike-trail.svg"],
    "description": "Ендуро-версія на довгоходій вилці 160 мм.",
    "inStock": 2,
    "color": "Чорний"
  }'
```

Очікувано: `HTTP/1.1 201` і JSON створеного велосипеда з призначеним `id` (наступний у черзі — 6).
У тілі запиту `id` не передається: його призначає сервер, тому вхідний DTO `BikeRequest`
цього поля взагалі не має.

---

## 5. Оновити велосипед (PUT → 200 OK)

```bash
curl -i -X PUT http://localhost:8080/api/bikes/1 \
  -H "Content-Type: application/json" \
  -d '{
    "model": "Trail 29 Pro 2025",
    "brand": "Ridex",
    "type": "Гірський",
    "price": 44500.00,
    "frameMaterial": "Алюміній",
    "frameSize": "L",
    "wheelSize": 29.0,
    "gears": 12,
    "weightKg": 13.20,
    "year": 2025,
    "imageUrl": "/images/bike-trail.svg",
    "images": ["/images/bike-trail.svg", "/images/bike-trail-2.svg"],
    "description": "Оновлена модель із трансмісією 1×12 і новою вилкою.",
    "inStock": 5,
    "color": "Чорний"
  }'
```

Очікувано: `HTTP/1.1 200` і велосипед з тим самим `id = 1`, але новими полями.

Неіснуючий id:

```bash
curl -i -X PUT http://localhost:8080/api/bikes/999 \
  -H "Content-Type: application/json" \
  -d '{"model":"Немає такого","brand":"Ridex","type":"Гірський","price":1000.00}'
```

Очікувано: `HTTP/1.1 404` — сервіс спершу перевіряє наявність і кидає `BikeNotFoundException`
(а не створює новий запис).

---

## 6. Видалити велосипед (DELETE → 204 No Content)

```bash
curl -i -X DELETE http://localhost:8080/api/bikes/2
```

Очікувано: `HTTP/1.1 204` і порожнє тіло.

Повторний виклик того самого запиту:

```bash
curl -i -X DELETE http://localhost:8080/api/bikes/2
```

Очікувано: `HTTP/1.1 404` — видаляти вже нічого.

---

## 6a. Помилки мають єдиний формат (ГЗ 1/4)

Усі помилки API повертаються одним типом `ErrorResponse`
(`status`, `error`, `message`, `details`) — його формує глобальний обробник
`GlobalExceptionHandler` (`@RestControllerAdvice`).

**Неіснуючий id → 404:**

```bash
curl -i http://localhost:8080/api/bikes/999
```

```json
{"status":404,"error":"Not Found","message":"Велосипед з id=999 не знайдено","details":[]}
```

**Невалідне тіло запиту → 400** (порожня модель, від'ємні ціна й залишок):

```bash
curl -i -X POST http://localhost:8080/api/bikes \
  -H "Content-Type: application/json" \
  -d '{"model":"","brand":"Ridex","type":"Гірський","price":-100,"inStock":-1}'
```

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Помилка валідації вхідних даних",
  "details": [
    "inStock: залишок не може бути від'ємним",
    "model: модель обов'язкова",
    "price: ціна має бути додатною"
  ]
}
```

Правила перевірки стоять на вхідному DTO `BikeRequest` (`@NotBlank` на моделі,
бренді й типі, `@Positive` на ціні, `@PositiveOrZero` на залишку), а в контролері
тіло позначено `@Valid`. Невалідний запит **до сервісу не доходить**.

**Нечисловий id у шляху → 400** (ПЗ 1/5):

```bash
curl -i http://localhost:8080/api/bikes/abc
```

```json
{"status":400,"error":"Bad Request","message":"Некоректне значення параметра запиту",
 "details":["id: очікувалось число, отримано «abc»"]}
```

---

## 7. Статичні зображення

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/images/bike-trail.svg
```

Очікувано: `200`. Файли лежать у `src/main/resources/static/images/`.

---

## Підсумкова таблиця

| Операція | Запит | Код |
|---|---|---|
| перелік | `GET /api/bikes` | 200 |
| фільтр за типом | `GET /api/bikes?type=<закодоване значення>` | 200 |
| фільтр за кольором (ПЗ 1/3) | `GET /api/bikes?color=<закодоване значення>` | 200 |
| обидва фільтри разом | `GET /api/bikes?type=...&color=...` | 200 |
| один велосипед | `GET /api/bikes/{id}` | 200 / 404 |
| створення | `POST /api/bikes` | 201 |
| оновлення | `PUT /api/bikes/{id}` | 200 / 404 |
| видалення | `DELETE /api/bikes/{id}` | 204 / 404 |
| невалідне тіло (ГЗ 1/4) | `POST` або `PUT` з порушенням правил | 400 |
| нечисловий id у шляху (ПЗ 1/5) | `GET /api/bikes/abc` | 400 |

> Дані зберігаються в пам'яті: після перезапуску застосунку сховище знову
> наповнюється п'ятьма стартовими велосипедами з `BikeSeeder`.

---

## 10. Сторінковий перелік (ПЗ 2/3)

Параметри: `page` (номер, з 0, типово 0), `size` (розмір, типово 20),
`sort=поле,asc|desc` (можна передати кілька разів).

**Перша сторінка, по 5 велосипедів:**

```bash
curl "http://localhost:8080/api/bikes/page?page=0&size=5"
```

```json
{
  "content": [
    { "id": 1, "model": "Trail 29 Pro", "brand": "Ridex", "type": "Гірський", "price": 41900.00, "imageUrl": "/images/bike-trail.svg" },
    { "id": 2, "model": "Trail 27 Sport", "brand": "Ridex", "type": "Гірський", "price": 28700.00, "imageUrl": "/images/bike-trail.svg" }
  ],
  "page": 0,
  "size": 5,
  "totalElements": 26,
  "totalPages": 6
}
```

**Друга сторінка — вже інші велосипеди:**

```bash
curl "http://localhost:8080/api/bikes/page?page=1&size=5"
```

Повертає `Hardrock 26`, `Road Carbon 2`, `Road Alu Sport`, `Aero Pro Team`,
`Endurance 105` — при тих самих `totalElements: 26` і `totalPages: 6`,
але `"page": 1`.

---

## 11. Сортування сторінки

```bash
curl "http://localhost:8080/api/bikes/page?size=3&sort=price,desc"
```

```json
{ "content": [
    { "model": "Aero Pro Team", "price": 94900.00 },
    { "model": "Road Carbon 2", "price": 86500.00 },
    { "model": "Gravel Carbon X", "price": 78600.00 } ],
  "page": 0, "size": 3, "totalElements": 26, "totalPages": 9 }
```

Кілька полів одночасно: `?sort=type,asc&sort=price,desc`.

---

## 12. Пагінація разом із фільтрами

```bash
curl -G --data-urlencode "type=Гірський" --data-urlencode "size=2" \
  http://localhost:8080/api/bikes/page
```

Поверне 2 велосипеди у `content`, але `"totalElements": 6` — підрахунок іде
**за тим самим фільтром**, а не по всьому каталогу.

Обидва фільтри разом із сортуванням:

```bash
curl -G --data-urlencode "type=Міський" --data-urlencode "color=Білий" \
     --data-urlencode "sort=price,asc" http://localhost:8080/api/bikes/page
```

---

## 13. SQL-view: велосипеди зі знижкою (оглядово)

View `bikes_discounted` створює міграція `004`; акційними вважаються велосипеди
дешевші за 20 000 грн.

```bash
curl http://localhost:8080/api/bikes/discounted
```

Повертає 10 позицій від `Kids Start 16` (5 600) до `Teen Gravel 26` (19 800).

Те саме сторінками (пагінація **поверх view**):

```bash
curl "http://localhost:8080/api/bikes/discounted/page?page=0&size=4"
```

```json
{ "content": [ { "model": "Kids Start 16", "price": 5600.00 }, ... ],
  "page": 0, "size": 4, "totalElements": 10, "totalPages": 3 }
```

---

## 14. Збережена функція: підрахунок за типом (оглядово)

Рахує сама база — функція `count_bikes_by_type(text)` з міграції `004`.

```bash
curl -G --data-urlencode "type=Гірський" http://localhost:8080/api/bikes/count   # → 6
curl -G --data-urlencode "type=Підлітковий" http://localhost:8080/api/bikes/count # → 4
curl http://localhost:8080/api/bikes/count                                        # → 26 (без типу — усі)
```

---

## 15. Перевірка, що схему й дані створив Liquibase

```bash
docker exec -it veloua-postgres psql -U veloua -d veloua \
  -c "SELECT id, author, filename, orderexecuted FROM databasechangelog ORDER BY orderexecuted;"
```

```
             id             |  author  |                     filename                     | orderexecuted
----------------------------+----------+--------------------------------------------------+---------------
 001-create-bikes           | bidziura | db/changelog/changes/001-create-bikes.yaml        |             1
 002-seed-bikes             | bidziura | db/changelog/changes/002-seed-bikes.yaml          |             2
 003-seed-more-bikes        | bidziura | db/changelog/changes/003-seed-more-bikes.yaml     |             3
 004-create-discounted-view | bidziura | db/changelog/changes/004-view-and-function.yaml   |             4
 004-create-count-function  | bidziura | db/changelog/changes/004-view-and-function.yaml   |             5
 005-fill-missing-photos    | bidziura | db/changelog/changes/005-fill-missing-photos.yaml |             6
```

Перелік таблиць (наші дві + дві службові Liquibase):

```bash
docker exec -it veloua-postgres psql -U veloua -d veloua -c "\dt"
```

---

## 16. Перевірка «з нуля» і зсув лічильника id

```bash
docker compose down -v        # видалити том разом із даними
docker compose up -d          # порожня база
./mvnw spring-boot:run        # міграції створять схему й 26 велосипедів самі
curl http://localhost:8080/api/bikes | jq length     # → 26
```

Перший створений через API велосипед отримує `id = 27`, а не `1` — бо
seed-міграції зсунули лічильник ідентичності:

```bash
curl -i -X POST http://localhost:8080/api/bikes \
  -H "Content-Type: application/json" \
  -d '{ "model": "Trail 29 Elite", "brand": "Ridex", "type": "Гірський", "price": 47500.00,
        "frameMaterial": "Карбон", "frameSize": "L", "wheelSize": 29.0, "gears": 12,
        "weightKg": 12.10, "year": 2026, "imageUrl": "/images/bike-trail.svg",
        "images": ["/images/bike-trail.svg", "/images/bike-trail-2.svg"],
        "description": "Новинка сезону 2026.", "inStock": 3, "color": "Сірий" }'
# → HTTP/1.1 201, у тілі "id": 27
```

Повторний старт застосунку міграції вдруге не застосовує — у логах
`Database is up to date, no changesets to execute`.

---

## 17. Той самий API без бази (профіль `inmemory`)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=inmemory
curl http://localhost:8080/api/bikes            # → 5 велосипедів BikeSeeder
curl "http://localhost:8080/api/bikes/page?size=2&sort=price,desc"
```

Контролер, сервіс, маппер і DTO — ті самі класи; підмінилася лише реалізація
`BikeRepository`. Дані при цьому знову зникають після перезапуску.

---

## 18. Доказ персистентності (дані переживають перезапуск)

Створити велосипед, **зупинити й запустити застосунок заново**, прочитати запис:

```bash
curl -s -X POST http://localhost:8080/api/bikes -H "Content-Type: application/json" \
  -d '{ "model": "Trail 29 Elite", "brand": "Ridex", "type": "Гірський", "price": 47500.00, ... }'
# → "id": 27

# ■ зупинити застосунок, ▶ запустити знову

curl http://localhost:8080/api/bikes/27
# → { "id": 27, "model": "Trail 29 Elite", "price": 47500.00, "color": "Сірий", ... }
```

Той самий рядок видно й у самій базі:

```bash
docker exec -it veloua-postgres psql -U veloua -d veloua \
  -c "SELECT id, model, brand, price, color FROM bikes WHERE id = 27;"
```

```
 id |     model      | brand |  price   | color
----+----------------+-------+----------+-------
 27 | Trail 29 Elite | Ridex | 47500.00 | Сірий
(1 row)
```

До Модуля 2 сховище було в пам'яті, і після перезапуску лишались тільки 5 велосипедів
сидера — тепер дані живуть у томі Docker і зникають лише разом із ним (`down -v`).

---

## 19. Повнотекстовий пошук (ГЗ 2/4)

Пошук іде по моделі, бренду, типу й опису — через стовпець `search_vector` з GIN-індексом.

```bash
curl -G --data-urlencode "q=Гравійний" http://localhost:8080/api/bikes/search
# → 5 велосипедів: Gravel One, Gravel Carbon X, Backroad 650, Teen Gravel 26, Gravel Adventure

curl -G --data-urlencode "q=Kidrex" http://localhost:8080/api/bikes/search
# → 4 підліткові велосипеди цього бренду

curl -G --data-urlencode "q=карбоновою" http://localhost:8080/api/bikes/search
# → Road Carbon 2 (слово з ОПИСУ, а не з назви — фільтр так не вміє)
```

**Кілька слів з'єднуються логічним «І», порядок не важливий:**

```bash
curl -G --data-urlencode "q=велосипед складається" http://localhost:8080/api/bikes/search
curl -G --data-urlencode "q=складається велосипед" http://localhost:8080/api/bikes/search
# обидва → Urban Folding 20
```

**Пошук працює зі словами, а не з підрядками** (на відміну від `LIKE '%…%'`):

```bash
curl -G --data-urlencode "q=рам" http://localhost:8080/api/bikes/search    # → []
curl -G --data-urlencode "q=рама" http://localhost:8080/api/bikes/search   # → знайде
```

Порожній запит повертає порожній перелік, а не весь каталог:

```bash
curl "http://localhost:8080/api/bikes/search"        # → []
```

Подивитися сам вектор і службові об'єкти в базі:

```bash
docker exec -it veloua-postgres psql -U veloua -d veloua \
  -c "SELECT id, model, left(search_vector::text, 60) FROM bikes WHERE id = 1;"
# → '1':21 '12':22 '120':14 '29':2 'pro':3 'ridex':4 'trail':1 ...

docker exec -it veloua-postgres psql -U veloua -d veloua \
  -c "SELECT indexname FROM pg_indexes WHERE tablename = 'bikes';"
# → bikes_pkey, idx_bikes_search_vector
```

---

## 20. Відгуки у MongoDB (ГЗ 2/4)

Відгуки — під-ресурс велосипеда; зберігаються не в PostgreSQL, а в колекції `reviews`
бази MongoDB.

**Додати відгук:**

```bash
curl -i -X POST http://localhost:8080/api/bikes/1/reviews \
  -H "Content-Type: application/json" \
  -d '{ "author": "Олег", "rating": 5,
        "text": "Пройшов 400 км Карпатами — підвіска тримає відмінно." }'
# → HTTP/1.1 201
```

**Прочитати відгуки (найновіші спершу):**

```bash
curl http://localhost:8080/api/bikes/1/reviews
```

```json
[
  { "id": "6b0b26f44f43087273da73ca", "bikeId": 1, "author": "Ірина", "rating": 4,
    "text": "Легкий, але сідло довелося міняти.", "createdAt": "2026-11-28T19:09:40.683Z" },
  { "id": "6b0b26f44f43087273da73c9", "bikeId": 1, "author": "Олег", "rating": 5,
    "text": "Пройшов 400 км Карпатами — підвіска тримає відмінно.", "createdAt": "2026-11-28T19:09:40.601Z" }
]
```

`id` — рядковий `ObjectId` із Mongo, `createdAt` ставить сервер.

**404, якщо велосипеда немає** (зовнішнього ключа між базами немає — перевіряє застосунок):

```bash
curl -i -X POST http://localhost:8080/api/bikes/999/reviews \
  -H "Content-Type: application/json" \
  -d '{ "author": "Олег", "rating": 5, "text": "Текст" }'
# → HTTP/1.1 404, тіло у форматі ErrorResponse
```

**400, якщо оцінка поза шкалою 1..5:**

```bash
curl -X POST http://localhost:8080/api/bikes/1/reviews \
  -H "Content-Type: application/json" \
  -d '{ "author": "Олег", "rating": 9, "text": "Текст" }'
```

```json
{ "status": 400, "error": "Bad Request", "message": "Помилка валідації вхідних даних",
  "details": ["rating: оцінка не може бути більшою за 5"] }
```

**Подивитися документи прямо в MongoDB:**

```bash
docker exec -it veloua-mongo mongosh veloua --quiet \
  --eval 'db.reviews.find({}, {bikeId:1, author:1, rating:1}).toArray()'
```

```
[
  { _id: ObjectId('6b0b26f44f43087273da73c9'), bikeId: Long('1'), author: 'Олег', rating: 5 },
  { _id: ObjectId('6b0b26f44f43087273da73ca'), bikeId: Long('1'), author: 'Ірина', rating: 4 }
]
```

---

# ПЗ 2/5 — складні запити, пагінація і пошук власної моделі

Усі виводи нижче зняті з робочого застосунку (`docker compose up -d` → `./mvnw spring-boot:run`)
на базі з 27 велосипедами: 26 стартових із міграцій плюс один, створений у розділі 18.

## 21. Дві різні сторінки переліку і сортування

```bash
curl "http://localhost:8080/api/bikes/page?page=0&size=5&sort=price,desc"
```

```
page 0, size 5, totalElements 27, totalPages 6
  9  Aero Pro Team    94900.00
  7  Road Carbon 2    86500.00
  19 Gravel Carbon X  78600.00
  4  Summit XC 29     64800.00
  17 Gravel One       54300.00
```

```bash
curl "http://localhost:8080/api/bikes/page?page=1&size=5&sort=price,desc"
```

```
page 1, totalElements 27
  10 Endurance 105    52300.00
  27 Trail 29 Elite   47500.00
  18 Gravel Adventure 47200.00
  20 Backroad 650     43100.00
  1  Trail 29 Pro     41900.00
```

Друга сторінка продовжує першу — жоден велосипед не повторюється, бо порядок заданий
(`sort=price,desc`), а не випадковий. `totalElements`/`totalPages` рахує окремий count-запит
`Page<T>` — тому клієнт знає, скільки сторінок гортати.

## 22. Пагінація разом із фільтром за полем

```bash
curl -G --data-urlencode "type=Гірський" \
  "http://localhost:8080/api/bikes/page?page=0&size=3&sort=price,asc"
```

```
totalElements 7, totalPages 3
  6 Hardrock 26     Гірський 18900.00
  5 Trail Lady 27   Гірський 26400.00
  2 Trail 27 Sport  Гірський 28700.00
```

Фільтр звузив каталог із 27 до 7 записів, і метадані показують кількість **уже
відфільтрованих** записів — `countQuery` повторює ті самі умови `WHERE`.

> Кирилицю в рядку запиту кодує `--data-urlencode`: Tomcat відхиляє сирі українські літери
> в URL (RFC 7230/3986) ще до контролера.

## 23. Повнотекстовий пошук: слово, кілька слів, релевантність

**Кілька слів звужують результат** (між ними логічне «І»):

```bash
curl -G --data-urlencode "q=гравійний"            .../api/bikes/search   # → 5
curl -G --data-urlencode "q=гравійний велосипед"  .../api/bikes/search   # → 4
curl -G --data-urlencode "q=гравійний карбоновий" .../api/bikes/search   # → 1 (Gravel Carbon X)
curl -G --data-urlencode "q=карбоновий гравійний" .../api/bikes/search   # → 1 (той самий)
```

Останні два запити відрізняються лише порядком слів — результат однаковий: `plainto_tsquery`
будує з тексту кон'юнкцію лексем, а не шукає фразу.

**Ранжування за `ts_rank`** — видно прямо в базі:

```bash
docker exec veloua-postgres psql -U veloua -d veloua -c \
  "select id, model, round(ts_rank(search_vector, plainto_tsquery('simple','гравійний'))::numeric,4) as rank
     from bikes
    where search_vector @@ plainto_tsquery('simple','гравійний')
    order by rank desc, id"
```

```
 id |      model       |  rank
----+------------------+--------
 17 | Gravel One       | 0.0760
 19 | Gravel Carbon X  | 0.0760
 20 | Backroad 650     | 0.0760
 25 | Teen Gravel 26   | 0.0760
 18 | Gravel Adventure | 0.0608
```

`Gravel Adventure` стоїть останнім саме за релевантністю: у чотирьох перших слово «гравійний»
зустрічається двічі (у типі й в описі), а в нього в описі стоїть інше слово — «Гравійник», тому
збіг лише один. Це і є різниця між «знайшло» і «знайшло та впорядкувало за вагою».

**Пошук за підрядком не працює — і це правильно:**

```bash
curl -G --data-urlencode "q=равійн" .../api/bikes/search   # → []
```

## 24. Проблема N+1 на галереї фото і як її прибрано

Галерея фото лежить в окремій таблиці `bike_images` і завантажується **ліниво**. Тому перелік,
який читає галерею кожного рядка, робить 1 запит на велосипеди + по одному на галерею кожного з
них. Дослід на 5 велосипедах (тест `GalleryNPlusOneTest`, лог Hibernate):

**Без `@EntityGraph` — 1 + 5 = 6 запитів:**

```
Hibernate:  select b1_0.id, b1_0.brand, ... from bikes b1_0
Hibernate:  select i1_0.bike_id, i1_0.position, i1_0.image_url from bike_images i1_0 where i1_0.bike_id=?
Hibernate:  select i1_0.bike_id, i1_0.position, i1_0.image_url from bike_images i1_0 where i1_0.bike_id=?
Hibernate:  select i1_0.bike_id, i1_0.position, i1_0.image_url from bike_images i1_0 where i1_0.bike_id=?
Hibernate:  select i1_0.bike_id, i1_0.position, i1_0.image_url from bike_images i1_0 where i1_0.bike_id=?
Hibernate:  select i1_0.bike_id, i1_0.position, i1_0.image_url from bike_images i1_0 where i1_0.bike_id=?
```

**З `@EntityGraph(attributePaths = {"images"})` — один запит:**

```
Hibernate:
    select b1_0.id, b1_0.brand, b1_0.color, ..., i1_0.bike_id, i1_0.position, i1_0.image_url, ...
    from bikes b1_0
    left join bike_images i1_0 on b1_0.id=i1_0.bike_id
    order by b1_0.id
```

Той самий дослід на робочому застосунку — ендпоінт вивантаження каталогу, який віддає **повні**
записи (отже читає галерею кожного велосипеда):

```bash
curl http://localhost:8080/api/bikes/export | python3 -c "import json,sys; d=json.load(sys.stdin); print(len(d),'записів, із галереєю:',sum(1 for b in d if b['images']))"
# → 27 записів, із галереєю: 27
```

У логах застосунку (`-Dspring.jpa.show-sql=true`) на цей запит — **один** `select` із
`left join bike_images`; жодного окремого запиту по `bike_images` немає:

```bash
grep -c "bike_images i1_0" app.log   # → 1 (і той — усередині запиту з JOIN)
grep -c "left join"        app.log   # → 1
```

Якби галереї вантажились ліниво, на ці 27 записів пішло б 28 звернень до бази замість одного.

## 25. Тести шару репозиторію (`@DataJpaTest` + Testcontainers)

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw test \
  -Dtest='BikeJpaRepositoryDataJpaTest,GalleryNPlusOneTest'
```

```
Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 -- BikeJpaRepositoryDataJpaTest
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- GalleryNPlusOneTest
BUILD SUCCESS
```

Тести йдуть проти справжнього PostgreSQL із контейнера (`postgres:16-alpine`), а не проти
вбудованої БД у пам'яті — інакше нативний запит із `tsvector`/`ts_rank` просто не виконався б.

---

# ПЗ 2/6 — документна колекція: повний CRUD і вкладені документи

Усі виводи нижче зняті з живого застосунку (`docker compose up -d` + `./mvnw spring-boot:run`),
база — `mongo:7` у контейнері `veloua-mongo`.

## 26. Повний CRUD одного відгуку

```bash
# створити (id призначає Mongo)
curl -s -X POST http://localhost:8080/api/bikes/1/reviews \
  -H 'Content-Type: application/json' \
  -d '{"author":"Олег","rating":5,"text":"Пройшов 300 км гравієм — рама тримає ідеально."}'
```
```json
{ "id": "6b12c635bd863a6db8beed20", "bikeId": 1, "author": "Олег", "rating": 5,
  "text": "Пройшов 300 км гравієм — рама тримає ідеально.",
  "createdAt": "2026-12-04T13:55:01.929545Z", "updatedAt": null, "replies": [] }
```

```bash
# прочитати ОДИН документ
curl -s http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20
# → той самий відгук; "updatedAt": null — його ще не редагували

# змінити (PUT): save по наявному _id — це ЗАМІНА документа, а не другий запис
curl -s -X PUT http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20 \
  -H 'Content-Type: application/json' \
  -d '{"author":"Олег","rating":4,"text":"Після сезону: втулка потребує обслуговування, оцінка нижча."}'
```
```json
{ "id": "6b12c635bd863a6db8beed20", "rating": 4,
  "text": "Після сезону: втулка потребує обслуговування, оцінка нижча.",
  "createdAt": "2026-12-04T13:55:01.929Z",
  "updatedAt": "2026-12-04T13:55:02.129648Z", "replies": [] }
```
Id той самий, `createdAt` не змінився, зате з'явився `updatedAt` — поле, якого в документі
до редагування не було взагалі.

```bash
# видалити
curl -s -o /dev/null -w "%{http_code}\n" -X DELETE \
  http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20
# → 204

curl -s -o /dev/null -w "%{http_code}\n" \
  http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20
# → 404 (документа більше немає)
```

## 27. Вкладений документ: відповідь на відгук

```bash
curl -s -X POST http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20/replies \
  -H 'Content-Type: application/json' \
  -d '{"author":"VeloUA","text":"Дякуємо! Запрошуємо на безкоштовне ТО втулки."}'
```
```json
{ "id": "6b12c635bd863a6db8beed20", "author": "Олег", "rating": 4,
  "replies": [ { "author": "VeloUA",
                 "text": "Дякуємо! Запрошуємо на безкоштовне ТО втулки.",
                 "createdAt": "2026-12-04T13:55:11.622886Z" } ] }
```
Відповідь прийшла **разом із відгуком**, бо так і зберігається — усередині того самого
документа. Другої колекції для відповідей не з'явилось.

## 28. Як документ лежить у самій базі

```bash
docker exec veloua-mongo mongosh veloua --quiet \
  --eval "db.reviews.findOne({_id: ObjectId('6b12c635bd863a6db8beed20')})"
```
```
{
  _id: ObjectId('6b12c635bd863a6db8beed20'),
  bikeId: Long('1'),
  author: 'Олег',
  rating: 4,
  text: 'Після сезону: втулка потребує обслуговування, оцінка нижча.',
  createdAt: ISODate('2026-12-04T13:55:01.929Z'),
  updatedAt: ISODate('2026-12-04T13:55:02.129Z'),
  replies: [
    { author: 'VeloUA', text: 'Дякуємо! Запрошуємо на безкоштовне ТО втулки.',
      createdAt: ISODate('2026-12-04T13:55:11.622Z') }
  ],
  _class: 'com.ua.bikeshop.domain.Review'
}
```

**Схеми в колекції немає** — документи різної форми лежать поряд:

```bash
docker exec veloua-mongo mongosh veloua --quiet \
  --eval "db.reviews.find({}, {author:1, updatedAt:1, 'replies.author':1}).toArray()"
```
```
[
  { _id: ObjectId('6b0b26f44f43087273da73c9'), author: 'Олег' },
  { _id: ObjectId('6b0b26f44f43087273da73ca'), author: 'Ірина' },
  { _id: ObjectId('6b12c635bd863a6db8beed20'), author: 'Олег',
    updatedAt: ISODate('2026-12-04T13:55:02.129Z'), replies: [ { author: 'VeloUA' } ] }
]
```
Перші два документи створені ще на ГЗ 2/4 і полів `updatedAt`/`replies` не мають узагалі —
міграція для цього не знадобилась.

## 29. Запит за ВКЛАДЕНИМ полем

```bash
# відгуки цього велосипеда, на які відповідав VeloUA (регістр не має значення)
curl -s "http://localhost:8080/api/bikes/1/reviews?replyAuthor=veloua"
# → 1 відгук: «Із відповіддю магазину», replies[0].author = "VeloUA"

curl -s "http://localhost:8080/api/bikes/1/reviews"
# → усі відгуки велосипеда (у прикладі — 2)
```
Похідний метод `findByBikeIdAndRepliesAuthorIgnoreCaseOrderByCreatedAtDescIdDesc`:
`RepliesAuthor` — це шлях `replies.author` усередині документа, збігу в будь-якому елементі
масиву достатньо.

## 30. Приналежність документа й помилки

```bash
# відгук належить велосипеду 1, а звертаємось через велосипед 2
curl -s http://localhost:8080/api/bikes/2/reviews/6b12c635bd863a6db8beed20
```
```json
{ "status": 404, "error": "Not Found",
  "message": "Відгук з id=6b12c635bd863a6db8beed20 не знайдено", "details": [] }
```
Те саме на `DELETE` через чужий велосипед — документ лишається на місці. Без цієї перевірки
за самим лише `_id` можна було б видалити чужий відгук: усі документи лежать в одній колекції.

```bash
# порожній текст відповіді
curl -s -X POST http://localhost:8080/api/bikes/1/reviews/6b12c635bd863a6db8beed20/replies \
  -H 'Content-Type: application/json' -d '{"author":"VeloUA","text":"  "}'
```
```json
{ "status": 400, "error": "Bad Request", "message": "Помилка валідації вхідних даних",
  "details": ["text: текст відповіді обов'язковий"] }
```

## 31. Тест документного шару (`@DataMongoTest` + Testcontainers)

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw test -Dtest='ReviewRepositoryMongoTest'
```
```
Tests run: 7, Failures: 0, Errors: 0, Skipped: 0 -- ReviewRepositoryMongoTest
BUILD SUCCESS
```

Повний прогін після ПЗ 2/6:
```
Tests run: 143, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```
