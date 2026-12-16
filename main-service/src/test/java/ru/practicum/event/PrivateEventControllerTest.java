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
import ru.practicum.event.controller.PrivateEventController;
import ru.practicum.event.dto.*;
import ru.practicum.event.service.EventService;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;
import ru.practicum.request.Status;
import ru.practicum.request.dto.*;
import ru.practicum.user.dto.UserShortDto;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PrivateEventController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class PrivateEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private EventService eventService;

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

    private EventShortDto buildShortDto(Long id, String title) {
        EventShortDto dto = new EventShortDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setAnnotation("Аннотация " + title);
        dto.setEventDate(LocalDateTime.now().plusDays(10));
        dto.setPaid(false);
        dto.setViews(0L);
        dto.setConfirmedRequests(0L);
        return dto;
    }

    private NewEventDto buildNewEventDto() {
        NewEventDto dto = new NewEventDto();
        dto.setAnnotation("Достаточно длинная аннотация события");
        dto.setDescription("Достаточно длинное описание события");
        dto.setTitle("Событие");
        dto.setEventDate(LocalDateTime.now().plusDays(10));
        dto.setCategory(1L);
        Location location = new Location();
        location.setLat(55.75);
        location.setLon(37.62);
        dto.setLocation(location);
        return dto;
    }

    private ParticipationRequestDto buildRequestDto(Long id) {
        ParticipationRequestDto dto = new ParticipationRequestDto();
        dto.setId(id);
        dto.setCreated(LocalDateTime.now());
        dto.setEvent(1L);
        dto.setRequester(2L);
        dto.setStatus(Status.PENDING);
        return dto;
    }

    @Test
    void postNewEvent_shouldReturn201AndDto() throws Exception {
        EventFullDto response = buildFullDto(1L, "Новое событие", State.PENDING);
        when(eventService.postNewEvent(eq(1L), any(NewEventDto.class))).thenReturn(response);

        mockMvc.perform(post("/users/1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildNewEventDto())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.state").value("PENDING"));
    }

    @Test
    void postNewEvent_withInvalidBody_shouldReturn400() throws Exception {
        NewEventDto invalid = new NewEventDto();
        invalid.setAnnotation("short"); // слишком короткая аннотация

        mockMvc.perform(post("/users/1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAllEventsByUserId_shouldReturn200AndList() throws Exception {
        when(eventService.getAllEventsByUserId(eq(1L), eq(0), eq(10)))
                .thenReturn(List.of(buildShortDto(1L, "A"), buildShortDto(2L, "B")));

        mockMvc.perform(get("/users/1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("A"))
                .andExpect(jsonPath("$[1].title").value("B"));
    }

    @Test
    void getEventByUserAndEventIds_shouldReturn200AndDto() throws Exception {
        EventFullDto response = buildFullDto(1L, "Моё событие", State.PENDING);
        when(eventService.getEventByUserAndEventIds(1L, 1L)).thenReturn(response);

        mockMvc.perform(get("/users/1/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Моё событие"));
    }

    @Test
    void getEventByUserAndEventIds_whenNotFound_shouldReturn404() throws Exception {
        when(eventService.getEventByUserAndEventIds(1L, 999L))
                .thenThrow(new NotFoundException("Событие с id=999 не найдено"));

        mockMvc.perform(get("/users/1/events/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchEventByUser_shouldReturn200AndDto() throws Exception {
        UpdateEventUserRequest request = new UpdateEventUserRequest();
        request.setTitle("Обновлённое");

        EventFullDto response = buildFullDto(1L, "Обновлённое", State.PENDING);
        when(eventService.patchEventByUser(eq(1L), eq(1L), any(UpdateEventUserRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/users/1/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Обновлённое"));
    }

    @Test
    void patchEventByUser_whenNotFound_shouldReturn404() throws Exception {
        UpdateEventUserRequest request = new UpdateEventUserRequest();
        request.setTitle("Обновлённое");

        when(eventService.patchEventByUser(eq(1L), eq(999L), any(UpdateEventUserRequest.class)))
                .thenThrow(new NotFoundException("Событие с id=999 не найдено"));

        mockMvc.perform(patch("/users/1/events/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchEventByUser_whenConflict_shouldReturn409() throws Exception {
        UpdateEventUserRequest request = new UpdateEventUserRequest();
        request.setTitle("Обновлённое");

        when(eventService.patchEventByUser(eq(1L), eq(1L), any(UpdateEventUserRequest.class)))
                .thenThrow(new ConflictException("Событие нельзя редактировать в текущем статусе"));

        mockMvc.perform(patch("/users/1/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void getEventRequests_shouldReturn200AndList() throws Exception {
        when(eventService.getEventRequests(1L, 1L))
                .thenReturn(List.of(buildRequestDto(10L), buildRequestDto(11L)));

        mockMvc.perform(get("/users/1/events/1/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(10L))
                .andExpect(jsonPath("$[1].id").value(11L));
    }

    @Test
    void updateRequestStatus_shouldReturn200AndResult() throws Exception {
        EventRequestStatusUpdateRequest request = new EventRequestStatusUpdateRequest();
        request.setRequestIds(List.of(10L));
        request.setStatus(Status.CONFIRMED);

        EventRequestStatusUpdateResult result = new EventRequestStatusUpdateResult();
        result.setConfirmedRequests(List.of(buildRequestDto(10L)));
        result.setRejectedRequests(List.of());

        when(eventService.updateRequestStatus(eq(1L), eq(1L), any(EventRequestStatusUpdateRequest.class)))
                .thenReturn(result);

        mockMvc.perform(patch("/users/1/events/1/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedRequests.length()").value(1))
                .andExpect(jsonPath("$.rejectedRequests.length()").value(0));
    }

    @Test
    void updateRequestStatus_withInvalidStatus_shouldReturn400() throws Exception {
        EventRequestStatusUpdateRequest invalid = new EventRequestStatusUpdateRequest();
        invalid.setRequestIds(List.of(10L));
        invalid.setStatus(null); // @NotNull на status

        mockMvc.perform(patch("/users/1/events/1/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
    }
}