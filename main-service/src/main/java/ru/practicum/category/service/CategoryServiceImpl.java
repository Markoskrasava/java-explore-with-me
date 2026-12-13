package ru.practicum.category.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.category.CategoryMapper;
import ru.practicum.category.CategoryRepository;
import ru.practicum.category.dto.CategoryDto;
import ru.practicum.category.dto.NewCategoryDto;
import ru.practicum.category.model.Category;
import ru.practicum.event.EventsRepository;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.exception.ValidationException;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categoryRepository;
    private final EventsRepository eventRepository;
    private final CategoryMapper categoryMapper;

    @Override
    @Transactional
    public CategoryDto postCategory(NewCategoryDto newCategoryDto) {
        if (categoryRepository.existsByName(newCategoryDto.getName())) {
            log.warn("Попытка создать категорию с существующим именем={}", newCategoryDto.getName());
            throw new ConflictException("Категория с именем " + newCategoryDto.getName() + " уже существует");
        }

        Category category = categoryMapper.toCategory(newCategoryDto);
        Category saved = categoryRepository.save(category);
        log.info("Создана категория: id={}, name={}", saved.getId(), saved.getName());
        return categoryMapper.toCategoryDto(saved);
    }

    @Override
    @Transactional
    public CategoryDto patchCategory(Long catId, CategoryDto categoryDto) {
        Category category = categoryRepository.findById(catId)
                .orElseThrow(() -> new NotFoundException("Категория с id=" + catId + " не найдена"));

        if (categoryDto.getName() != null && !categoryDto.getName().equals(category.getName())) {
            if (categoryRepository.existsByName(categoryDto.getName())) {
                log.warn("Попытка переименовать категорию в существующее имя={}", categoryDto.getName());
                throw new ConflictException("Категория с именем " + categoryDto.getName() + " уже существует");
            }
            category.setName(categoryDto.getName());
        }

        Category saved = categoryRepository.save(category);
        log.info("Обновлена категория: id={}, name={}", saved.getId(), saved.getName());
        return categoryMapper.toCategoryDto(saved);
    }

    @Override
    @Transactional
    public void deleteCategory(Long catId) {
        Category category = categoryRepository.findById(catId)
                .orElseThrow(() -> new NotFoundException("Категория с id=" + catId + " не найдена"));

        if (eventRepository.existsByCategoryId(catId)) {
            log.warn("Попытка удалить категорию id={}, к которой привязаны события", catId);
            throw new ConflictException("Нельзя удалить категорию, к которой привязаны события");
        }

        categoryRepository.delete(category);
        log.info("Удалена категория: id={}", catId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryDto> getAllCategories(Integer from, Integer size) {
        validatePagination(from, size);

        Pageable pageable = PageRequest.of(0, from + size);
        List<Category> page = categoryRepository.findAll(pageable).getContent();

        return page.stream()
                .skip(from)
                .limit(size)
                .map(categoryMapper::toCategoryDto)
                .toList();
    }

    private void validatePagination(Integer from, Integer size) {
        if (from == null || from < 0) {
            throw new ValidationException("Параметр from не может быть отрицательным");
        }
        if (size == null || size <= 0) {
            throw new ValidationException("Параметр size должен быть больше нуля");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryDto getCategoryById(Long catId) {
        Category category = categoryRepository.findById(catId)
                .orElseThrow(() -> new NotFoundException("Категория с id=" + catId + " не найдена"));

        return categoryMapper.toCategoryDto(category);
    }
}
