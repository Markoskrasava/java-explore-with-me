package ru.practicum.request;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;
import ru.practicum.request.dto.ParticipationRequestDto;
import ru.practicum.request.service.RequestService;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PrivateRequestController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class PrivateRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RequestService requestService;

    private ParticipationRequestDto buildRequestDto(Long id, Long eventId, Long requesterId, Status status) {
        ParticipationRequestDto dto = new ParticipationRequestDto();
        dto.setId(id);
        dto.setCreated(LocalDateTime.now());
        dto.setEvent(eventId);
        dto.setRequester(requesterId);
        dto.setStatus(status);
        return dto;
    }

    @Test
    void postNewRequest_shouldReturn201AndDto() throws Exception {
        ParticipationRequestDto response = buildRequestDto(1L, 10L, 1L, Status.PENDING);

        when(requestService.postNewRequest(eq(1L), eq(10L))).thenReturn(response);

        mockMvc.perform(post("/users/1/requests")
                        .param("eventId", "10"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.event").value(10L))
                .andExpect(jsonPath("$.requester").value(1L))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void postNewRequest_whenConflict_shouldReturn409() throws Exception {
        when(requestService.postNewRequest(eq(1L), eq(10L)))
                .thenThrow(new ConflictException("Вы уже подали заявку на это событие"));

        mockMvc.perform(post("/users/1/requests")
                        .param("eventId", "10"))
                .andExpect(status().isConflict());
    }

    @Test
    void postNewRequest_whenNotFound_shouldReturn404() throws Exception {
        when(requestService.postNewRequest(eq(1L), eq(999L)))
                .thenThrow(new NotFoundException("Событие с id=999 не найдено"));

        mockMvc.perform(post("/users/1/requests")
                        .param("eventId", "999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelRequest_shouldReturn200AndDto() throws Exception {
        ParticipationRequestDto response = buildRequestDto(1L, 10L, 1L, Status.CANCELED);

        when(requestService.cancelRequest(1L, 1L)).thenReturn(response);

        mockMvc.perform(patch("/users/1/requests/1/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.status").value("CANCELED"));
    }

    @Test
    void cancelRequest_whenNotFound_shouldReturn404() throws Exception {
        when(requestService.cancelRequest(1L, 999L))
                .thenThrow(new NotFoundException("Заявка с id=999 не найдена"));

        mockMvc.perform(patch("/users/1/requests/999/cancel"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getUserRequests_shouldReturn200AndList() throws Exception {
        ParticipationRequestDto first = buildRequestDto(1L, 10L, 1L, Status.PENDING);
        ParticipationRequestDto second = buildRequestDto(2L, 11L, 1L, Status.CONFIRMED);

        when(requestService.getUserRequests(1L)).thenReturn(List.of(first, second));

        mockMvc.perform(get("/users/1/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[1].id").value(2L));
    }

    @Test
    void getUserRequests_whenUserNotFound_shouldReturn404() throws Exception {
        when(requestService.getUserRequests(999L))
                .thenThrow(new NotFoundException("Пользователь с id=999 не найден"));

        mockMvc.perform(get("/users/999/requests"))
                .andExpect(status().isNotFound());
    }
}