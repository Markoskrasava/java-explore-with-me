package ru.practicum.compilation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.CategoryRepository;
import ru.practicum.category.model.Category;

import ru.practicum.compilation.dto.CompilationDto;
import ru.practicum.compilation.dto.NewCompilationDto;
import ru.practicum.compilation.dto.UpdateCompilationRequest;
import ru.practicum.compilation.service.CompilationService;
import ru.practicum.event.dto.State;
import ru.practicum.event.model.Event;
import ru.practicum.event.EventsRepository;
import ru.practicum.exception.NotFoundException;
import ru.practicum.user.model.User;
import ru.practicum.user.UserRepository;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = MainServiceApplication.class)
@ActiveProfiles("test")
@Transactional
class CompilationServiceImplTest {

    @Autowired
    private CompilationService compilationService;

    @Autowired
    private EventsRepository eventsRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    private Event event1;
    private Event event2;

    @BeforeEach
    void setUp() {
        User initiator = new User();
        initiator.setName("Инициатор");
        initiator.setEmail("initiator@test.com");
        userRepository.save(initiator);

        Category category = new Category();
        category.setName("Категория");
        categoryRepository.save(category);

        event1 = createEvent("Событие 1", initiator, category);
        event2 = createEvent("Событие 2", initiator, category);
    }

    private Event createEvent(String title, User initiator, Category category) {
        Event event = new Event();
        event.setAnnotation("Аннотация события " + title);
        event.setDescription("Описание события " + title);
        event.setTitle(title);
        event.setEventDate(LocalDateTime.now().plusDays(10));
        event.setCreatedOn(LocalDateTime.now());
        event.setPaid(false);
        event.setParticipantLimit(0);
        event.setRequestModeration(true);
        event.setState(State.PUBLISHED);
        event.setInitiator(initiator);
        event.setCategory(category);
        event.setLat(55.75);
        event.setLon(37.62);
        return eventsRepository.save(event);
    }

    @Test
    void postNewCompilation_shouldSaveAndReturnDto() {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("Летние концерты");
        request.setPinned(true);
        request.setEvents(List.of(event1.getId(), event2.getId()));

        CompilationDto created = compilationService.postNewCompilation(request);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getTitle()).isEqualTo("Летние концерты");
        assertThat(created.getPinned()).isTrue();
        assertThat(created.getEvents()).hasSize(2);
        assertThat(created.getEvents()).extracting("id")
                .containsExactlyInAnyOrder(event1.getId(), event2.getId());
    }

    @Test
    void postNewCompilation_withoutEvents_shouldSaveEmptyCompilation() {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("Без событий");
        request.setPinned(false);
        request.setEvents(List.of());

        CompilationDto created = compilationService.postNewCompilation(request);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getEvents()).isEmpty();
    }

    @Test
    void postNewCompilation_withNullPinned_shouldDefaultToFalse() {
        NewCompilationDto request = new NewCompilationDto();
        request.setTitle("Без pinned");
        request.setPinned(null);
        request.setEvents(List.of());

        CompilationDto created = compilationService.postNewCompilation(request);

        assertThat(created.getPinned()).isFalse();
    }

    @Test
    void patchCompilation_shouldUpdateTitleAndPinned() {
        NewCompilationDto createReq = new NewCompilationDto();
        createReq.setTitle("Старое название");
        createReq.setPinned(true);
        createReq.setEvents(List.of(event1.getId()));
        CompilationDto created = compilationService.postNewCompilation(createReq);

        UpdateCompilationRequest updateReq = new UpdateCompilationRequest();
        updateReq.setTitle("Новое название");
        updateReq.setPinned(false);

        CompilationDto updated = compilationService.patchCompilation(created.getId(), updateReq);

        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getTitle()).isEqualTo("Новое название");
        assertThat(updated.getPinned()).isFalse();
        assertThat(updated.getEvents()).hasSize(1);
        assertThat(updated.getEvents().get(0).getId()).isEqualTo(event1.getId());
    }

    @Test
    void patchCompilation_shouldUpdateEvents() {
        NewCompilationDto createReq = new NewCompilationDto();
        createReq.setTitle("Подборка");
        createReq.setPinned(false);
        createReq.setEvents(List.of(event1.getId()));
        CompilationDto created = compilationService.postNewCompilation(createReq);

        UpdateCompilationRequest updateReq = new UpdateCompilationRequest();
        updateReq.setEvents(List.of(event2.getId()));

        CompilationDto updated = compilationService.patchCompilation(created.getId(), updateReq);

        assertThat(updated.getEvents()).hasSize(1);
        assertThat(updated.getEvents().get(0).getId()).isEqualTo(event2.getId());
    }

    @Test
    void patchCompilation_withOnlyTitle_shouldNotChangeEvents() {
        NewCompilationDto createReq = new NewCompilationDto();
        createReq.setTitle("Старое название");
        createReq.setPinned(false);
        createReq.setEvents(List.of(event1.getId()));
        CompilationDto created = compilationService.postNewCompilation(createReq);

        UpdateCompilationRequest updateReq = new UpdateCompilationRequest();
        updateReq.setTitle("Только название");

        CompilationDto updated = compilationService.patchCompilation(created.getId(), updateReq);

        assertThat(updated.getTitle()).isEqualTo("Только название");
        assertThat(updated.getEvents()).hasSize(1);
        assertThat(updated.getEvents().get(0).getId()).isEqualTo(event1.getId());
    }

    @Test
    void patchCompilation_whenNotFound_shouldThrowNotFound() {
        UpdateCompilationRequest updateReq = new UpdateCompilationRequest();
        updateReq.setTitle("Новое название");

        assertThatThrownBy(() -> compilationService.patchCompilation(999L, updateReq))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteCompilation_shouldRemoveCompilation() {
        NewCompilationDto createReq = new NewCompilationDto();
        createReq.setTitle("Удаляемая");
        createReq.setPinned(false);
        createReq.setEvents(List.of());
        CompilationDto created = compilationService.postNewCompilation(createReq);

        compilationService.deleteCompilation(created.getId());

        assertThatThrownBy(() -> compilationService.getCompilationById(created.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteCompilation_whenNotFound_shouldThrowNotFound() {
        assertThatThrownBy(() -> compilationService.deleteCompilation(999L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getAllCompilations_withoutFilter_shouldReturnAll() {
        createCompilation("A", true, List.of());
        createCompilation("B", false, List.of());
        createCompilation("C", true, List.of(event1.getId()));

        List<CompilationDto> all = compilationService.getAllCompilations(null, 0, 10);

        assertThat(all).hasSize(3);
        assertThat(all).extracting(CompilationDto::getTitle)
                .containsExactlyInAnyOrder("A", "B", "C");
    }

    @Test
    void getAllCompilations_withPinnedTrue_shouldReturnOnlyPinned() {
        createCompilation("A", true, List.of());
        createCompilation("B", false, List.of());
        createCompilation("C", true, List.of());

        List<CompilationDto> pinned = compilationService.getAllCompilations(true, 0, 10);

        assertThat(pinned).hasSize(2);
        assertThat(pinned).extracting(CompilationDto::getTitle)
                .containsExactlyInAnyOrder("A", "C");
        assertThat(pinned).allMatch(CompilationDto::getPinned);
    }

    @Test
    void getAllCompilations_withPinnedFalse_shouldReturnOnlyUnpinned() {
        createCompilation("A", true, List.of());
        createCompilation("B", false, List.of());
        createCompilation("C", false, List.of());

        List<CompilationDto> unpinned = compilationService.getAllCompilations(false, 0, 10);

        assertThat(unpinned).hasSize(2);
        assertThat(unpinned).extracting(CompilationDto::getTitle)
                .containsExactlyInAnyOrder("B", "C");
        assertThat(unpinned).noneMatch(CompilationDto::getPinned);
    }

    @Test
    void getAllCompilations_withPagination_shouldReturnPage() {
        for (int i = 0; i < 5; i++) {
            createCompilation("Compilation-" + i, false, List.of());
        }

        List<CompilationDto> page = compilationService.getAllCompilations(null, 0, 3);

        assertThat(page).hasSize(3);
    }

    @Test
    void getCompilationById_shouldReturn() {
        NewCompilationDto createReq = new NewCompilationDto();
        createReq.setTitle("Найдётся");
        createReq.setPinned(true);
        createReq.setEvents(List.of(event1.getId()));
        CompilationDto created = compilationService.postNewCompilation(createReq);

        CompilationDto found = compilationService.getCompilationById(created.getId());

        assertThat(found.getId()).isEqualTo(created.getId());
        assertThat(found.getTitle()).isEqualTo("Найдётся");
        assertThat(found.getEvents()).hasSize(1);
    }

    @Test
    void getCompilationById_whenNotFound_shouldThrowNotFound() {
        assertThatThrownBy(() -> compilationService.getCompilationById(999L))
                .isInstanceOf(NotFoundException.class);
    }

    private CompilationDto createCompilation(String title, Boolean pinned, List<Long> eventIds) {
        NewCompilationDto req = new NewCompilationDto();
        req.setTitle(title);
        req.setPinned(pinned);
        req.setEvents(eventIds);
        return compilationService.postNewCompilation(req);
    }
}