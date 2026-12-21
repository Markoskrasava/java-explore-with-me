package ru.practicum.category;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.category.dto.NewCategoryDto;
import ru.practicum.category.service.CategoryService;
import ru.practicum.event.EventsRepository;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = MainServiceApplication.class)
@ActiveProfiles("test")
@Transactional
class CategoryServiceImplTest {

    @Autowired
    private CategoryService categoryService;

    @MockBean
    private EventsRepository eventsRepository;

    @Test
    void postCategory_shouldSaveAndReturnDto() {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Концерты");

        CategoryDto created = categoryService.postCategory(request);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("Концерты");
    }

    @Test
    void postCategory_withDuplicateName_shouldThrowConflict() {
        NewCategoryDto first = new NewCategoryDto();
        first.setName("Концерты");
        categoryService.postCategory(first);

        NewCategoryDto duplicate = new NewCategoryDto();
        duplicate.setName("Концерты");

        assertThatThrownBy(() -> categoryService.postCategory(duplicate))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void patchCategory_shouldUpdateName() {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Старое имя");
        CategoryDto created = categoryService.postCategory(request);

        CategoryDto patch = new CategoryDto();
        patch.setName("Новое имя");

        CategoryDto updated = categoryService.patchCategory(created.getId(), patch);

        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getName()).isEqualTo("Новое имя");
    }

    @Test
    void patchCategory_whenNotFound_shouldThrowNotFound() {
        CategoryDto patch = new CategoryDto();
        patch.setName("Новое имя");

        assertThatThrownBy(() -> categoryService.patchCategory(999L, patch))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void patchCategory_withDuplicateName_shouldThrowConflict() {
        NewCategoryDto first = new NewCategoryDto();
        first.setName("Первая");
        categoryService.postCategory(first);

        NewCategoryDto second = new NewCategoryDto();
        second.setName("Вторая");
        CategoryDto secondCreated = categoryService.postCategory(second);

        CategoryDto patch = new CategoryDto();
        patch.setName("Первая");

        assertThatThrownBy(() -> categoryService.patchCategory(secondCreated.getId(), patch))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deleteCategory_shouldRemoveCategory() {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Удаляемая");
        CategoryDto created = categoryService.postCategory(request);

        when(eventsRepository.existsByCategoryId(created.getId())).thenReturn(false);

        categoryService.deleteCategory(created.getId());

        assertThatThrownBy(() -> categoryService.getCategoryById(created.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteCategory_whenNotFound_shouldThrowNotFound() {
        when(eventsRepository.existsByCategoryId(anyLong())).thenReturn(false);

        assertThatThrownBy(() -> categoryService.deleteCategory(999L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteCategory_whenHasEvents_shouldThrowConflict() {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("С событиями");
        CategoryDto created = categoryService.postCategory(request);

        when(eventsRepository.existsByCategoryId(created.getId())).thenReturn(true);

        assertThatThrownBy(() -> categoryService.deleteCategory(created.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getAllCategories_shouldReturnAll() {
        NewCategoryDto first = new NewCategoryDto();
        first.setName("A");
        categoryService.postCategory(first);

        NewCategoryDto second = new NewCategoryDto();
        second.setName("B");
        categoryService.postCategory(second);

        List<CategoryDto> all = categoryService.getAllCategories(0, 10);

        assertThat(all).hasSize(2);
        assertThat(all).extracting(CategoryDto::getName)
                .containsExactlyInAnyOrder("A", "B");
    }

    @Test
    void getAllCategories_withPagination_shouldReturnPage() {
        for (int i = 0; i < 5; i++) {
            NewCategoryDto request = new NewCategoryDto();
            request.setName("Category-" + i);
            categoryService.postCategory(request);
        }

        List<CategoryDto> page = categoryService.getAllCategories(0, 3);

        assertThat(page).hasSize(3);
    }

    @Test
    void getCategoryById_shouldReturn() {
        NewCategoryDto request = new NewCategoryDto();
        request.setName("Найдётся");
        CategoryDto created = categoryService.postCategory(request);

        CategoryDto found = categoryService.getCategoryById(created.getId());

        assertThat(found.getId()).isEqualTo(created.getId());
        assertThat(found.getName()).isEqualTo("Найдётся");
    }

    @Test
    void getCategoryById_whenNotFound_shouldThrowNotFound() {
        assertThatThrownBy(() -> categoryService.getCategoryById(999L))
                .isInstanceOf(NotFoundException.class);
    }
}