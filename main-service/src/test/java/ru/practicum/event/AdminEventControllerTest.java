package ru.practicum.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.event.controller.AdminEventController;
import ru.practicum.event.dto.*;
import ru.practicum.event.service.EventService;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;
import ru.practicum.user.dto.UserShortDto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminEventController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class AdminEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private EventService eventService;

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private EventFullDto buildFullDto(Long id, String title, State state) {
        CategoryDto category = new CategoryDto();
        category.setId(1L);
        category.setName("Концерты");

        UserShortDto initiator = new UserShortDto();
        initiator.setId(1L);
        initiator.setName("Иван");

        Location location = new Location();
        location.setLat(55.75);
        location.setLon(37.62);

        EventFullDto dto = new EventFullDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setAnnotation("Аннотация события " + title);
        dto.setDescription("Описание события " + title);
        dto.setCategory(category);
        dto.setInitiator(initiator);
        dto.setLocation(location);
        dto.setEventDate(LocalDateTime.now().plusDays(10));
        dto.setCreatedOn(LocalDateTime.now());
        dto.setPaid(false);
        dto.setParticipantLimit(0);
        dto.setRequestModeration(true);
        dto.setState(state);
        dto.setConfirmedRequests(0L);
        dto.setViews(0L);
        return dto;
    }

    @Test
    void getAllEventsByParams_withoutFilters_shouldReturn200AndList() throws Exception {
        EventFullDto first = buildFullDto(1L, "Событие 1", State.PUBLISHED);
        EventFullDto second = buildFullDto(2L, "Событие 2", State.PENDING);

        when(eventService.getAllEventsByParams(null, null, null, null, null, 0, 10))
                .thenReturn(List.of(first, second));

        mockMvc.perform(get("/admin/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].state").value("PUBLISHED"))
                .andExpect(jsonPath("$[1].id").value(2L))
                .andExpect(jsonPath("$[1].state").value("PENDING"));
    }

    @Test
    void getAllEventsByParams_withUsersFilter_shouldPassParamToService() throws Exception {
        EventFullDto event = buildFullDto(1L, "Событие", State.PUBLISHED);

        when(eventService.getAllEventsByParams(eq(List.of(1L, 2L)), isNull(), isNull(),
                isNull(), isNull(), eq(0), eq(10)))
                .thenReturn(List.of(event));

        mockMvc.perform(get("/admin/events")
                        .param("users", "1", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void getAllEventsByParams_withStatesAndCategories_shouldPassParamsToService() throws Exception {
        when(eventService.getAllEventsByParams(isNull(),
                eq(List.of(State.PUBLISHED, State.PENDING)),
                eq(List.of(5L)),
                isNull(), isNull(), eq(0), eq(10)))
                .thenReturn(List.of());

        mockMvc.perform(get("/admin/events")
                        .param("states", "PUBLISHED", "PENDING")
                        .param("categories", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllEventsByParams_withDateRange_shouldPassParsedDatesToService() throws Exception {
        LocalDateTime start = LocalDateTime.of(2030, 1, 1, 10, 0, 0);
        LocalDateTime end = LocalDateTime.of(2030, 2, 1, 10, 0, 0);

        when(eventService.getAllEventsByParams(isNull(), isNull(), isNull(),
                eq(start), eq(end), eq(0), eq(10)))
                .thenReturn(List.of());

        mockMvc.perform(get("/admin/events")
                        .param("rangeStart", start.format(FORMATTER))
                        .param("rangeEnd", end.format(FORMATTER)))
                .andExpect(status().isOk());
    }

    @Test
    void getAllEventsByParams_withPagination_shouldPassParamsToService() throws Exception {
        when(eventService.getAllEventsByParams(isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(5), eq(3)))
                .thenReturn(List.of());

        mockMvc.perform(get("/admin/events")
                        .param("from", "5")
                        .param("size", "3"))
                .andExpect(status().isOk());
    }

    @Test
    void patchEvent_withPublishAction_shouldReturn200AndDto() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setStateAction(StateAction.PUBLISH_EVENT);

        EventFullDto response = buildFullDto(1L, "Событие", State.PUBLISHED);

        when(eventService.patchEvent(eq(1L), any(UpdateEventAdminRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/admin/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.state").value("PUBLISHED"));
    }

    @Test
    void patchEvent_withRejectAction_shouldReturn200AndDto() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setStateAction(StateAction.REJECT_EVENT);

        EventFullDto response = buildFullDto(1L, "Событие", State.CANCELED);

        when(eventService.patchEvent(eq(1L), any(UpdateEventAdminRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/admin/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CANCELED"));
    }

    @Test
    void patchEvent_withTooShortAnnotation_shouldReturn400() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setAnnotation("short");

        mockMvc.perform(patch("/admin/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchEvent_withTooLongTitle_shouldReturn400() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setTitle("A".repeat(121));

        mockMvc.perform(patch("/admin/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchEvent_whenNotFound_shouldReturn404() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setStateAction(StateAction.PUBLISH_EVENT);

        when(eventService.patchEvent(eq(999L), any(UpdateEventAdminRequest.class)))
                .thenThrow(new NotFoundException("Событие с id=999 не найдено"));

        mockMvc.perform(patch("/admin/events/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchEvent_withInvalidStateTransition_shouldReturn409() throws Exception {
        UpdateEventAdminRequest request = new UpdateEventAdminRequest();
        request.setStateAction(StateAction.PUBLISH_EVENT);

        when(eventService.patchEvent(eq(1L), any(UpdateEventAdminRequest.class)))
                .thenThrow(new ConflictException("Событие можно опубликовать только если оно в состоянии ожидания"));

        mockMvc.perform(patch("/admin/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }
}