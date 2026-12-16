package ru.practicum.category;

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
import ru.practicum.category.controller.AdminCategoryController;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.category.dto.NewCategoryDto;
import ru.practicum.category.service.CategoryService;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminCategoryController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class AdminCategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CategoryService categoryService;

    @Test
    void createCategory_shouldReturn201AndDto() throws Exception {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Концерты");

        CategoryDto response = new CategoryDto();
        response.setId(1L);
        response.setName("Концерты");

        when(categoryService.postCategory(any(NewCategoryDto.class))).thenReturn(response);

        mockMvc.perform(post("/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.name").value("Концерты"));
    }

    @Test
    void createCategory_withDuplicateName_shouldReturn409() throws Exception {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Концерты");

        when(categoryService.postCategory(any(NewCategoryDto.class)))
                .thenThrow(new ConflictException("Категория с именем Концерты уже существует"));

        mockMvc.perform(post("/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void createCategory_withBlankName_shouldReturn400() throws Exception {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("");

        mockMvc.perform(post("/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateCategory_shouldReturn200AndDto() throws Exception {
        CategoryDto request = new CategoryDto();
        request.setName("Новое имя");

        CategoryDto response = new CategoryDto();
        response.setId(1L);
        response.setName("Новое имя");

        when(categoryService.patchCategory(eq(1L), any(CategoryDto.class))).thenReturn(response);

        mockMvc.perform(patch("/admin/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.name").value("Новое имя"));
    }

    @Test
    void updateCategory_whenNotFound_shouldReturn404() throws Exception {
        CategoryDto request = new CategoryDto();
        request.setName("Новое имя");

        when(categoryService.patchCategory(eq(999L), any(CategoryDto.class)))
                .thenThrow(new NotFoundException("Категория с id=999 не найдена"));

        mockMvc.perform(patch("/admin/categories/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteCategory_shouldReturn204() throws Exception {
        mockMvc.perform(delete("/admin/categories/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteCategory_whenNotFound_shouldReturn404() throws Exception {
        doThrow(new NotFoundException("Категория с id=999 не найдена"))
                .when(categoryService).deleteCategory(999L);

        mockMvc.perform(delete("/admin/categories/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteCategory_whenHasEvents_shouldReturn409() throws Exception {
        doThrow(new ConflictException("Нельзя удалить категорию, к которой привязаны события"))
                .when(categoryService).deleteCategory(1L);

        mockMvc.perform(delete("/admin/categories/1"))
                .andExpect(status().isConflict());
    }
}

