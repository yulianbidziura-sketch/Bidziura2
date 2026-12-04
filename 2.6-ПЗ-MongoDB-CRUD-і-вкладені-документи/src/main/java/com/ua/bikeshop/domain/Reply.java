package com.ua.bikeshop.domain;

import java.time.Instant;

/**
 * Відповідь на відгук (ПЗ 2/6).
 *
 * ШАР: domain. Це НЕ окремий документ і НЕ окрема колекція: {@code Reply}
 * лежить масивом {@code replies} усередині документа {@link Review}. У цьому й
 * полягає перевага документної моделі — вкладена структура зберігається разом з
 * батьківським документом, читається одним запитом і не потребує ні другої
 * таблиці, ні {@code JOIN}, як було б у реляційній базі.
 *
 * Анотації тут не потрібні: Spring Data MongoDB відображає вкладений об'єкт у
 * піддокумент сам, за полями класу.
 */
public class Reply {

    private String author;

    private String text;

    private Instant createdAt;

    public Reply() {
    }

    public Reply(String author, String text, Instant createdAt) {
        this.author = author;
        this.text = text;
        this.createdAt = createdAt;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
