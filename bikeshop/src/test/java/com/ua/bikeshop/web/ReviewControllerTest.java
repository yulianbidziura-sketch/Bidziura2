package com.ua.bikeshop.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.bikeshop.exception.BikeNotFoundException;
import com.ua.bikeshop.exception.ReviewNotFoundException;
import com.ua.bikeshop.service.ReviewService;
import com.ua.bikeshop.web.dto.ReplyDto;
import com.ua.bikeshop.web.dto.ReplyRequest;
import com.ua.bikeshop.web.dto.ReviewDto;
import com.ua.bikeshop.web.dto.ReviewRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Зріз веб-шару для відгуків (ГЗ 2/4; CRUD документів — ПЗ 2/6): жодної бази,
 * сервіс замокано — перевіряється сам контролер: вкладені маршрути, коди
 * 200/201/204/400/404 і те, що невалідне тіло до сервісу не доходить.
 */
@WebMvcTest(ReviewController.class)
class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ReviewService reviewService;

    @Test
    void list_returnsReviewsOfBike() throws Exception {
        when(reviewService.findByBike(1L)).thenReturn(List.of(review()));

        mockMvc.perform(get("/api/bikes/1/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].author").value("Олег"))
                .andExpect(jsonPath("$[0].rating").value(5))
                .andExpect(jsonPath("$[0].bikeId").value(1));
    }

    @Test
    void list_returns404WhenServiceSaysBikeIsMissing() throws Exception {
        when(reviewService.findByBike(999L)).thenThrow(new BikeNotFoundException(999L));

        mockMvc.perform(get("/api/bikes/999/reviews"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    void add_returns201WithCreatedReview() throws Exception {
        when(reviewService.add(eq(1L), any(ReviewRequest.class))).thenReturn(review());

        mockMvc.perform(post("/api/bikes/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReviewRequest("Олег", 5, "Чудовий велосипед"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("65f0c1a2b3c4d5e6f7a8b9c0"));
    }

    @Test
    void add_returns400AndDoesNotCallServiceWhenRatingIsZero() throws Exception {
        mockMvc.perform(post("/api/bikes/1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReviewRequest("Олег", 0, "Текст"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("rating: оцінка не може бути меншою за 1"));

        verify(reviewService, never()).add(any(), any());
    }

    // --- ПЗ 2/6: читання одного документа, зміна, видалення, вкладена відповідь ---

    @Test
    void one_returnsSingleReview() throws Exception {
        when(reviewService.findOne(1L, ID)).thenReturn(review());

        mockMvc.perform(get("/api/bikes/1/reviews/" + ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID))
                .andExpect(jsonPath("$.author").value("Олег"));
    }

    @Test
    void one_returns404WhenReviewBelongsToAnotherBike() throws Exception {
        when(reviewService.findOne(2L, ID)).thenThrow(new ReviewNotFoundException(ID));

        mockMvc.perform(get("/api/bikes/2/reviews/" + ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Відгук з id=" + ID + " не знайдено"));
    }

    @Test
    void update_returns200WithEditedReview() throws Exception {
        when(reviewService.update(eq(1L), eq(ID), any(ReviewRequest.class))).thenReturn(edited());

        mockMvc.perform(put("/api/bikes/1/reviews/" + ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReviewRequest("Олег", 4, "Після сезону оцінка нижча"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
    }

    @Test
    void update_returns400AndDoesNotCallServiceWhenTextIsBlank() throws Exception {
        mockMvc.perform(put("/api/bikes/1/reviews/" + ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReviewRequest("Олег", 4, "  "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("text: текст відгуку обов'язковий"));

        verify(reviewService, never()).update(any(), anyString(), any());
    }

    @Test
    void delete_returns204AndNoBody() throws Exception {
        mockMvc.perform(delete("/api/bikes/1/reviews/" + ID))
                .andExpect(status().isNoContent());

        verify(reviewService).delete(1L, ID);
    }

    @Test
    void delete_returns404WhenServiceSaysReviewIsMissing() throws Exception {
        doThrow(new ReviewNotFoundException(ID)).when(reviewService).delete(1L, ID);

        mockMvc.perform(delete("/api/bikes/1/reviews/" + ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void addReply_returns201WithReviewContainingReply() throws Exception {
        when(reviewService.addReply(eq(1L), eq(ID), any(ReplyRequest.class))).thenReturn(withReply());

        mockMvc.perform(post("/api/bikes/1/reviews/" + ID + "/replies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReplyRequest("VeloUA", "Дякуємо за відгук!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replies.length()").value(1))
                .andExpect(jsonPath("$.replies[0].author").value("VeloUA"));
    }

    @Test
    void list_withReplyAuthor_goesToNestedFieldQuery() throws Exception {
        when(reviewService.findByBikeAndReplyAuthor(1L, "VeloUA")).thenReturn(List.of(withReply()));

        mockMvc.perform(get("/api/bikes/1/reviews").param("replyAuthor", "VeloUA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(reviewService, never()).findByBike(any());
    }

    private static final String ID = "65f0c1a2b3c4d5e6f7a8b9c0";

    private static ReviewDto review() {
        return new ReviewDto(ID, 1L, "Олег", 5, "Чудовий велосипед",
                Instant.parse("2026-11-28T10:15:30Z"), null, List.of());
    }

    private static ReviewDto edited() {
        return new ReviewDto(ID, 1L, "Олег", 4, "Після сезону оцінка нижча",
                Instant.parse("2026-11-28T10:15:30Z"),
                Instant.parse("2026-12-04T09:00:00Z"), List.of());
    }

    private static ReviewDto withReply() {
        return new ReviewDto(ID, 1L, "Олег", 5, "Чудовий велосипед",
                Instant.parse("2026-11-28T10:15:30Z"), null,
                List.of(new ReplyDto("VeloUA", "Дякуємо за відгук!",
                        Instant.parse("2026-12-04T09:05:00Z"))));
    }
}
