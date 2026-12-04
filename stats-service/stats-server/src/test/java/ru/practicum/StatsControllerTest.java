package ru.practicum;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.controller.StatsController;
import ru.practicum.dto.EndpointHitDto;
import ru.practicum.dto.ViewStatsDto;
import ru.practicum.service.StatsService;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @MockBean
    private StatsService statsService;

    @Test
    void shouldCreateHit() throws Exception {
        EndpointHitDto dto = new EndpointHitDto();
        dto.setApp("ewm-main-service");
        dto.setUri("/events/1");
        dto.setIp("127.0.0.1");
        dto.setTimestamp(LocalDateTime.now());

        mockMvc.perform(post("/hit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(dto)))
                .andExpect(status().isCreated());
    }

    @Test
    void shouldReturn400WhenAppIsBlank() throws Exception {
        EndpointHitDto dto = new EndpointHitDto();
        dto.setApp("");
        dto.setUri("/events/1");
        dto.setIp("127.0.0.1");
        dto.setTimestamp(LocalDateTime.now());

        mockMvc.perform(post("/hit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldGetStats() throws Exception {
        ViewStatsDto stats = new ViewStatsDto("ewm-main-service", "/events/1", 5L);
        when(statsService.findStats(any(), any(), any())).thenReturn(List.of(stats));

        mockMvc.perform(get("/stats")
                        .param("start", "2024-05-01 00:00:00")
                        .param("end", "2024-05-30 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].app").value("ewm-main-service"))
                .andExpect(jsonPath("$[0].hits").value(5));
    }

    @Test
    void shouldGetUniqueStats() throws Exception {
        ViewStatsDto stats = new ViewStatsDto("ewm-main-service", "/events/1", 2L);
        when(statsService.findUniqueStats(any(), any(), any())).thenReturn(List.of(stats));

        mockMvc.perform(get("/stats")
                        .param("start", "2024-05-01 00:00:00")
                        .param("end", "2024-05-30 23:59:59")
                        .param("unique", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hits").value(2));
    }
}
