package ru.practicum.compilation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.compilation.controller.PublicCompilationController;
import ru.practicum.compilation.dto.CompilationDto;
import ru.practicum.compilation.service.CompilationService;
import ru.practicum.event.dto.EventShortDto;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PublicCompilationController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class PublicCompilationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CompilationService compilationService;

    private CompilationDto buildCompilation(Long id, String title, Boolean pinned) {
        CompilationDto dto = new CompilationDto();
        dto.setId(id);
        dto.setTitle(title);
        dto.setPinned(pinned);

        EventShortDto event = new EventShortDto();
        event.setId(100L);
        event.setTitle("Событие в подборке");
        event.setEventDate(LocalDateTime.now().plusDays(5));
        dto.setEvents(List.of(event));
        return dto;
    }

    @Test
    void getAllCompilations_withoutFilters_shouldReturn200AndList() throws Exception {
        CompilationDto first = buildCompilation(1L, "Летние концерты", true);
        CompilationDto second = buildCompilation(2L, "Зимние выставки", false);

        when(compilationService.getAllCompilations(null, 0, 10))
                .thenReturn(List.of(first, second));

        mockMvc.perform(get("/compilations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].title").value("Летние концерты"))
                .andExpect(jsonPath("$[0].pinned").value(true))
                .andExpect(jsonPath("$[1].id").value(2L))
                .andExpect(jsonPath("$[1].title").value("Зимние выставки"))
                .andExpect(jsonPath("$[1].pinned").value(false));
    }

    @Test
    void getAllCompilations_withPinnedTrue_shouldPassParamToService() throws Exception {
        when(compilationService.getAllCompilations(true, 0, 10))
                .thenReturn(List.of(buildCompilation(1L, "Закреплённая", true)));

        mockMvc.perform(get("/compilations").param("pinned", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pinned").value(true));
    }

    @Test
    void getAllCompilations_withPinnedFalse_shouldPassParamToService() throws Exception {
        when(compilationService.getAllCompilations(false, 0, 10))
                .thenReturn(List.of(buildCompilation(2L, "Обычная", false)));

        mockMvc.perform(get("/compilations").param("pinned", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pinned").value(false));
    }

    @Test
    void getAllCompilations_withPagination_shouldPassParamsToService() throws Exception {
        when(compilationService.getAllCompilations(null, 5, 3))
                .thenReturn(List.of());

        mockMvc.perform(get("/compilations")
                        .param("from", "5")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllCompilations_emptyResult_shouldReturnEmptyArray() throws Exception {
        when(compilationService.getAllCompilations(null, 0, 10)).thenReturn(List.of());

        mockMvc.perform(get("/compilations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getCompilationById_shouldReturn200AndDto() throws Exception {
        CompilationDto compilation = buildCompilation(5L, "Одна подборка", true);

        when(compilationService.getCompilationById(5L)).thenReturn(compilation);

        mockMvc.perform(get("/compilations/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5L))
                .andExpect(jsonPath("$.title").value("Одна подборка"))
                .andExpect(jsonPath("$.pinned").value(true))
                .andExpect(jsonPath("$.events.length()").value(1))
                .andExpect(jsonPath("$.events[0].id").value(100L));
    }

    @Test
    void getCompilationById_whenNotFound_shouldReturn404() throws Exception {
        when(compilationService.getCompilationById(eq(999L)))
                .thenThrow(new NotFoundException("Подборка с id=999 не найдена"));

        mockMvc.perform(get("/compilations/999"))
                .andExpect(status().isNotFound());
    }
}