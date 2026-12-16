package ru.practicum.compilation;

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
import ru.practicum.compilation.controller.AdminCompilationController;
import ru.practicum.compilation.dto.CompilationDto;
import ru.practicum.compilation.dto.NewCompilationDto;
import ru.practicum.compilation.dto.UpdateCompilationRequest;
import ru.practicum.compilation.service.CompilationService;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminCompilationController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class AdminCompilationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CompilationService compilationService;

    @Test
    void postNewCompilation_shouldReturn201AndDto() throws Exception {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("Летние концерты");
        request.setPinned(true);
        request.setEvents(List.of(1L, 2L));

        CompilationDto response = new CompilationDto();
        response.setId(1L);
        response.setTitle("Летние концерты");
        response.setPinned(true);
        response.setEvents(List.of());

        when(compilationService.postNewCompilation(any(NewCompilationDto.class))).thenReturn(response);

        mockMvc.perform(post("/admin/compilations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Летние концерты"))
                .andExpect(jsonPath("$.pinned").value(true));
    }

    @Test
    void postNewCompilation_withBlankTitle_shouldReturn400() throws Exception {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("");
        request.setPinned(false);
        request.setEvents(List.of());

        mockMvc.perform(post("/admin/compilations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void postNewCompilation_withTooLongTitle_shouldReturn400() throws Exception {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("A".repeat(51));
        request.setPinned(false);
        request.setEvents(List.of());

        mockMvc.perform(post("/admin/compilations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchCompilation_shouldReturn200AndDto() throws Exception {
        UpdateCompilationRequest request = new UpdateCompilationRequest();
        request.setTitle("Новое название");
        request.setPinned(false);
        request.setEvents(List.of(3L));

        CompilationDto response = new CompilationDto();
        response.setId(5L);
        response.setTitle("Новое название");
        response.setPinned(false);
        response.setEvents(List.of());

        when(compilationService.patchCompilation(eq(5L), any(UpdateCompilationRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/admin/compilations/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5L))
                .andExpect(jsonPath("$.title").value("Новое название"))
                .andExpect(jsonPath("$.pinned").value(false));
    }

    @Test
    void patchCompilation_withTooLongTitle_shouldReturn400() throws Exception {
        UpdateCompilationRequest request = new UpdateCompilationRequest();
        request.setTitle("A".repeat(51));

        mockMvc.perform(patch("/admin/compilations/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchCompilation_whenNotFound_shouldReturn404() throws Exception {
        UpdateCompilationRequest request = new UpdateCompilationRequest();
        request.setTitle("Новое название");

        when(compilationService.patchCompilation(eq(999L), any(UpdateCompilationRequest.class)))
                .thenThrow(new NotFoundException("Подборка с id=999 не найдена"));

        mockMvc.perform(patch("/admin/compilations/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteCompilation_shouldReturn204() throws Exception {
        mockMvc.perform(delete("/admin/compilations/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteCompilation_whenNotFound_shouldReturn404() throws Exception {
        doThrow(new NotFoundException("Подборка с id=999 не найдена"))
                .when(compilationService).deleteCompilation(999L);

        mockMvc.perform(delete("/admin/compilations/999"))
                .andExpect(status().isNotFound());
    }
}