package ru.practicum.category;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.controller.PublicCategoryController;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.category.service.CategoryService;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PublicCategoryController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class PublicCategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CategoryService categoryService;

    @Test
    void getAllCategories_shouldReturn200AndList() throws Exception {
        CategoryDto first = new CategoryDto();
        first.setId(1L);
        first.setName("Концерты");

        CategoryDto second = new CategoryDto();
        second.setId(2L);
        second.setName("Выставки");

        when(categoryService.getAllCategories(0, 10)).thenReturn(List.of(first, second));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].name").value("Концерты"))
                .andExpect(jsonPath("$[1].id").value(2L))
                .andExpect(jsonPath("$[1].name").value("Выставки"));
    }

    @Test
    void getAllCategories_withPagination_shouldPassParamsToService() throws Exception {
        when(categoryService.getAllCategories(5, 3)).thenReturn(List.of());

        mockMvc.perform(get("/categories")
                        .param("from", "5")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllCategories_emptyResult_shouldReturnEmptyArray() throws Exception {
        when(categoryService.getAllCategories(0, 10)).thenReturn(List.of());

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getCategoryById_shouldReturn200AndDto() throws Exception {
        CategoryDto category = new CategoryDto();
        category.setId(1L);
        category.setName("Концерты");

        when(categoryService.getCategoryById(1L)).thenReturn(category);

        mockMvc.perform(get("/categories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.name").value("Концерты"));
    }

    @Test
    void getCategoryById_whenNotFound_shouldReturn404() throws Exception {
        when(categoryService.getCategoryById(eq(999L)))
                .thenThrow(new NotFoundException("Категория с id=999 не найдена"));

        mockMvc.perform(get("/categories/999"))
                .andExpect(status().isNotFound());
    }
}