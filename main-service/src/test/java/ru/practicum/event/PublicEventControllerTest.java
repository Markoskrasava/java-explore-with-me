package ru.practicum.event;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.event.controller.PublicEventController;
import ru.practicum.event.dto.EventFullDto;
import ru.practicum.event.dto.EventShortDto;
import ru.practicum.event.dto.State;
import ru.practicum.event.service.EventService;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;
import ru.practicum.exception.ValidationException;
import ru.practicum.user.dto.UserShortDto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PublicEventController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class PublicEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private EventService eventService;

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private EventShortDto buildShortDto(Long id, String title) {
        CategoryDto category = new CategoryDto();
        category.setId(1L);
        category.setName("Концерты");

        UserShortDto initiator = new UserShortDto();
        initiator.setId(10L);
        initiator.setName("Иван");

        EventShortDto dto = new EventShortDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setAnnotation("Аннотация " + title);
        dto.setCategory(category);
        dto.setInitiator(initiator);
        dto.setEventDate(LocalDateTime.now().plusDays(5));
        dto.setPaid(false);
        dto.setViews(0L);
        dto.setConfirmedRequests(0L);
        return dto;
    }

    private EventFullDto buildFullDto(Long id, String title) {
        EventFullDto dto = new EventFullDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setAnnotation("Аннотация " + title);
        dto.setDescription("Описание " + title);
        dto.setEventDate(LocalDateTime.now().plusDays(5));
        dto.setCreatedOn(LocalDateTime.now());
        dto.setPaid(false);
        dto.setParticipantLimit(0);
        dto.setRequestModeration(true);
        dto.setState(State.PUBLISHED);
        dto.setConfirmedRequests(0L);
        dto.setViews(0L);
        return dto;
    }

    @Test
    void getAllEventsByFilters_withoutFilters_shouldReturn200AndList() throws Exception {
        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of(buildShortDto(1L, "A"), buildShortDto(2L, "B")));

        mockMvc.perform(get("/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].title").value("A"))
                .andExpect(jsonPath("$[1].id").value(2L))
                .andExpect(jsonPath("$[1].title").value("B"));
    }

    @Test
    void getAllEventsByFilters_withTextAndCategories_shouldPassParamsToService() throws Exception {
        when(eventService.getAllEventsByFilters(
                eq("дрель"), eq(List.of(1L, 2L)), isNull(), isNull(), isNull(),
                eq(false), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of(buildShortDto(1L, "Дрель")));

        mockMvc.perform(get("/events")
                        .param("text", "дрель")
                        .param("categories", "1", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void getAllEventsByFilters_withPaidAndOnlyAvailable_shouldPassParamsToService() throws Exception {
        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), eq(true), isNull(), isNull(),
                eq(true), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/events")
                        .param("paid", "true")
                        .param("onlyAvailable", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllEventsByFilters_withDateRange_shouldParseDates() throws Exception {
        LocalDateTime start = LocalDateTime.of(2030, 1, 1, 10, 0, 0);
        LocalDateTime end = LocalDateTime.of(2030, 2, 1, 10, 0, 0);

        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), eq(start), eq(end),
                eq(false), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/events")
                        .param("rangeStart", start.format(FORMATTER))
                        .param("rangeEnd", end.format(FORMATTER)))
                .andExpect(status().isOk());
    }

    @Test
    void getAllEventsByFilters_withSort_shouldPassParamToService() throws Exception {
        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), eq("VIEWS"), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/events").param("sort", "VIEWS"))
                .andExpect(status().isOk());
    }

    @Test
    void getAllEventsByFilters_withPagination_shouldPassParamsToService() throws Exception {
        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), isNull(), eq(5), eq(3), eq("127.0.0.1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/events")
                        .param("from", "5")
                        .param("size", "3"))
                .andExpect(status().isOk());
    }

    @Test
    void getAllEventsByFilters_emptyResult_shouldReturnEmptyArray() throws Exception {
        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllEventsByFilters_invalidDateRange_shouldReturn400() throws Exception {
        LocalDateTime start = LocalDateTime.of(2030, 1, 1, 10, 0, 0);
        LocalDateTime end = LocalDateTime.of(2030, 2, 1, 10, 0, 0);

        when(eventService.getAllEventsByFilters(
                isNull(), isNull(), isNull(), eq(start), eq(end),
                eq(false), isNull(), eq(0), eq(10), eq("127.0.0.1")))
                .thenThrow(new ValidationException("rangeStart не может быть позже rangeEnd"));

        mockMvc.perform(get("/events")
                        .param("rangeStart", start.format(FORMATTER))
                        .param("rangeEnd", end.format(FORMATTER)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getEventById_shouldReturn200AndDto() throws Exception {
        when(eventService.getEventById(eq(1L), anyString()))
                .thenReturn(buildFullDto(1L, "Событие"));

        mockMvc.perform(get("/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Событие"))
                .andExpect(jsonPath("$.state").value("PUBLISHED"));
    }

    @Test
    void getEventById_whenNotFound_shouldReturn404() throws Exception {
        when(eventService.getEventById(eq(999L), anyString()))
                .thenThrow(new NotFoundException("Событие с id=999 не найдено"));

        mockMvc.perform(get("/events/999"))
                .andExpect(status().isNotFound());
    }
}