package com.ua.bikeshop.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.bikeshop.exception.BikeNotFoundException;
import com.ua.bikeshop.service.BikeService;
import com.ua.bikeshop.web.dto.BikeCardDto;
import com.ua.bikeshop.web.dto.BikeDetailDto;
import com.ua.bikeshop.web.dto.BikeRequest;
import com.ua.bikeshop.web.dto.PageDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Тест веб-шару (зріз): піднімається лише веб-шар (@WebMvcTest), сервіс
 * підставлено моком — перевіряється САМЕ контролер: маршрути, статуси
 * (200/201/204/400/404), структура JSON і фільтри переліку.
 *
 * ГЗ 1/4: разом із контролером зріз піднімає і {@code @RestControllerAdvice},
 * тому тут же перевіряється єдиний формат тіла помилки.
 *
 * ПЗ 2/3: додано перевірку пагінованого ендпоінта — що Spring сам збирає
 * {@code Pageable} з параметрів запиту і що назовні йде структура PageDto
 * (вміст + метадані). Бази тут немає взагалі: предмет перевірки — веб-шар.
 */
@WebMvcTest(BikeController.class)
class BikeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private BikeService bikeService;

    @Test
    void page_returnsPageDtoStructure() throws Exception {
        when(bikeService.findPage(eq(null), eq(null), any(Pageable.class)))
                .thenReturn(new PageDto<>(List.of(card()), 0, 5, 12, 3));

        mockMvc.perform(get("/api/bikes/page").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].model").value("Trail 29 Pro"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(12))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void page_passesRequestParametersIntoPageable() throws Exception {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        when(bikeService.findPage(eq("Гірський"), eq(null), captor.capture()))
                .thenReturn(new PageDto<>(List.of(card()), 1, 5, 12, 3));

        mockMvc.perform(get("/api/bikes/page")
                        .param("type", "Гірський")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sort", "price,desc"))
                .andExpect(status().isOk());

        Pageable pageable = captor.getValue();
        assertThat(pageable.getPageNumber()).isEqualTo(1);
        assertThat(pageable.getPageSize()).isEqualTo(5);
        assertThat(pageable.getSort().getOrderFor("price").getDirection().isDescending()).isTrue();
    }

    @Test
    void count_returnsPlainNumberFromService() throws Exception {
        when(bikeService.countByType("Гірський")).thenReturn(7L);

        mockMvc.perform(get("/api/bikes/count").param("type", "Гірський"))
                .andExpect(status().isOk())
                .andExpect(content().string("7"));
    }

    @Test
    void search_delegatesQueryToService() throws Exception {
        when(bikeService.search("карбон")).thenReturn(List.of(card()));

        mockMvc.perform(get("/api/bikes/search").param("q", "карбон"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].model").value("Trail 29 Pro"));
    }

    @Test
    void list_returnsBikeCards() throws Exception {
        when(bikeService.findAll(null, null)).thenReturn(List.of(card()));

        mockMvc.perform(get("/api/bikes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].model").value("Trail 29 Pro"))
                .andExpect(jsonPath("$[0].brand").value("Ridex"))
                .andExpect(jsonPath("$[0].imageUrl").value("/images/bike-trail.svg"));
    }

    @Test
    void list_passesTypeFilterToService() throws Exception {
        when(bikeService.findAll("Гірський", null)).thenReturn(List.of(card()));

        mockMvc.perform(get("/api/bikes").param("type", "Гірський"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("Гірський"));

        verify(bikeService).findAll("Гірський", null);
    }

    @Test
    void list_passesColorFilterToService() throws Exception {
        when(bikeService.findAll(null, "Чорний")).thenReturn(List.of(card()));

        mockMvc.perform(get("/api/bikes").param("color", "Чорний"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(bikeService).findAll(null, "Чорний");
    }

    @Test
    void list_passesBothFiltersToService() throws Exception {
        when(bikeService.findAll("Гірський", "Чорний")).thenReturn(List.of(card()));

        mockMvc.perform(get("/api/bikes")
                        .param("type", "Гірський")
                        .param("color", "Чорний"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(bikeService).findAll("Гірський", "Чорний");
    }

    @Test
    void getOne_returnsBikeDetail() throws Exception {
        when(bikeService.findById(1L)).thenReturn(detail(1L, "Trail 29 Pro"));

        mockMvc.perform(get("/api/bikes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.frameMaterial").value("Алюміній"))
                .andExpect(jsonPath("$.gears").value(12))
                .andExpect(jsonPath("$.images.length()").value(2));
    }

    @Test
    void getOne_returns404WhenMissing() throws Exception {
        when(bikeService.findById(999L)).thenThrow(new BikeNotFoundException(999L));

        mockMvc.perform(get("/api/bikes/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getOne_404hasStructuredBody() throws Exception {
        // @WebMvcTest сканує @ControllerAdvice, тому тіло помилки формує
        // GlobalExceptionHandler — перевіряємо саме його формат (ГЗ 1/4)
        when(bikeService.findById(999L)).thenThrow(new BikeNotFoundException(999L));

        mockMvc.perform(get("/api/bikes/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Велосипед з id=999 не знайдено"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details.length()").value(0));
    }

    @Test
    void create_returns400WhenModelIsBlankAndPriceIsNegative() throws Exception {
        BikeRequest invalid = new BikeRequest("  ", "Ridex", "Гірський", new BigDecimal("-1.00"),
                "Алюміній", "L", new BigDecimal("29.0"), 12, new BigDecimal("13.40"), 2024,
                "/images/bike-trail.svg", List.of("/images/bike-trail.svg"),
                "Гірський велосипед", 6, "Чорний");

        mockMvc.perform(post("/api/bikes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Помилка валідації вхідних даних"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details.length()").value(2));

        verify(bikeService, never()).create(any(BikeRequest.class));   // до сервісу не дійшло
    }

    @Test
    void update_returns400WhenTypeIsMissing() throws Exception {
        BikeRequest invalid = new BikeRequest("Trail 29 Pro", "Ridex", null,
                new BigDecimal("41900.00"), "Алюміній", "L", new BigDecimal("29.0"), 12,
                new BigDecimal("13.40"), 2024, "/images/bike-trail.svg",
                List.of("/images/bike-trail.svg"), "Гірський велосипед", 6, "Чорний");

        mockMvc.perform(put("/api/bikes/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("type: тип велосипеда обов'язковий"));

        verify(bikeService, never()).update(any(Long.class), any(BikeRequest.class));
    }

    @Test
    void create_returns201WithCreatedBike() throws Exception {
        when(bikeService.create(any(BikeRequest.class))).thenReturn(detail(6L, "Enduro 29"));

        mockMvc.perform(post("/api/bikes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("Enduro 29"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(6))
                .andExpect(jsonPath("$.model").value("Enduro 29"));
    }

    @Test
    void update_returns200WithUpdatedBike() throws Exception {
        when(bikeService.update(eq(1L), any(BikeRequest.class)))
                .thenReturn(detail(1L, "Trail 29 Pro 2025"));

        mockMvc.perform(put("/api/bikes/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("Trail 29 Pro 2025"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.model").value("Trail 29 Pro 2025"));
    }

    @Test
    void update_returns404WhenMissing() throws Exception {
        when(bikeService.update(eq(999L), any(BikeRequest.class)))
                .thenThrow(new BikeNotFoundException(999L));

        mockMvc.perform(put("/api/bikes/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("Немає такого"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void getOne_returns400WhenIdIsNotANumber() throws Exception {
        // /api/bikes/abc — @PathVariable не може перетворити текст на Long (ПЗ 1/5)
        mockMvc.perform(get("/api/bikes/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Некоректне значення параметра запиту"))
                .andExpect(jsonPath("$.details.length()").value(1));
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/bikes/1"))
                .andExpect(status().isNoContent());

        verify(bikeService).delete(1L);
    }

    @Test
    void delete_returns404WhenMissing() throws Exception {
        doThrow(new BikeNotFoundException(999L)).when(bikeService).delete(999L);

        mockMvc.perform(delete("/api/bikes/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void export_returnsFullRecordsWithGallery() throws Exception {
        when(bikeService.exportCatalog())
                .thenReturn(List.of(detail(1L, "Trail 29 Pro"), detail(2L, "Road Carbon 2")));

        mockMvc.perform(get("/api/bikes/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].model").value("Trail 29 Pro"))
                // у вивантаженні — повні записи, тобто й галерея фото
                .andExpect(jsonPath("$[0].images.length()").value(2))
                .andExpect(jsonPath("$[1].description").value("Гірський велосипед"));
    }

    @Test
    void export_pathIsNotTakenForBikeId() throws Exception {
        // перевірка порядку маршрутів: /export не має потрапити в /{id}
        when(bikeService.exportCatalog()).thenReturn(List.of());

        mockMvc.perform(get("/api/bikes/export"))
                .andExpect(status().isOk());

        verify(bikeService).exportCatalog();
        verify(bikeService, never()).findById(any());
    }

    private BikeCardDto card() {
        return new BikeCardDto(1L, "Trail 29 Pro", "Ridex", "Гірський",
                new BigDecimal("41900.00"), "/images/bike-trail.svg");
    }

    private BikeDetailDto detail(Long id, String model) {
        return new BikeDetailDto(id, model, "Ridex", "Гірський", new BigDecimal("41900.00"),
                "Алюміній", "L", new BigDecimal("29.0"), 12, new BigDecimal("13.40"), 2024,
                "/images/bike-trail.svg",
                List.of("/images/bike-trail.svg", "/images/bike-trail-2.svg"),
                "Гірський велосипед", 6, "Чорний");
    }

    private BikeRequest request(String model) {
        return new BikeRequest(model, "Ridex", "Гірський", new BigDecimal("41900.00"),
                "Алюміній", "L", new BigDecimal("29.0"), 12, new BigDecimal("13.40"), 2024,
                "/images/bike-trail.svg", List.of("/images/bike-trail.svg"),
                "Гірський велосипед", 6, "Чорний");
    }
}
