package ru.practicum.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.CategoryRepository;
import ru.practicum.category.model.Category;
import ru.practicum.client.StatsClient;
import ru.practicum.dto.EndpointHitDto;
import ru.practicum.dto.ViewStatsDto;
import ru.practicum.event.dto.*;
import ru.practicum.event.model.Event;
import ru.practicum.event.service.EventService;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.exception.ValidationException;
import ru.practicum.request.RequestRepository;
import ru.practicum.request.Status;
import ru.practicum.request.dto.EventRequestStatusUpdateRequest;
import ru.practicum.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.request.model.Request;
import ru.practicum.request.service.RequestService;
import ru.practicum.user.UserRepository;
import ru.practicum.user.model.User;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = MainServiceApplication.class)
@ActiveProfiles("test")
@Transactional
class EventServiceImplTest {

    @Autowired
    private EventService eventService;

    @Autowired
    private EventsRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private RequestRepository requestRepository;

    @MockBean
    private StatsClient statsClient;

    @MockBean
    private RequestService requestService;

    private User initiator;
    private User otherUser;
    private Category category;

    @BeforeEach
    void setUp() {
        initiator = saveUser("Инициатор", "initiator@test.com");
        otherUser = saveUser("Другой", "other@test.com");
        category = saveCategory("Концерты");

        when(statsClient.getStats(any(), any(), anyList(), anyBoolean()))
                .thenReturn(List.of());
    }

    private User saveUser(String name, String email) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        return userRepository.save(user);
    }

    private Category saveCategory(String name) {
        Category category = new Category();
        category.setName(name);
        return categoryRepository.save(category);
    }

    private Event saveEvent(String title, User owner, Category category,
                            State state, Integer participantLimit, LocalDateTime eventDate) {
        Event event = new Event();
        event.setAnnotation("Аннотация события " + title);
        event.setDescription("Описание события " + title);
        event.setTitle(title);
        event.setEventDate(eventDate);
        event.setCreatedOn(LocalDateTime.now());
        event.setPaid(false);
        event.setParticipantLimit(participantLimit);
        event.setRequestModeration(true);
        event.setState(state);
        event.setInitiator(owner);
        event.setCategory(category);
        event.setLat(55.75);
        event.setLon(37.62);
        return eventRepository.save(event);
    }

    private NewEventDto buildNewEventDto(Long categoryId, LocalDateTime eventDate) {
        NewEventDto dto = new NewEventDto();
        dto.setAnnotation("Достаточно длинная аннотация события");
        dto.setDescription("Достаточно длинное описание события");
        dto.setTitle("Событие");
        dto.setEventDate(eventDate);
        dto.setCategory(categoryId);
        Location location = new Location();
        location.setLat(55.75);
        location.setLon(37.62);
        dto.setLocation(location);
        return dto;
    }

    @Test
    void postNewEvent_shouldCreateEventInPendingState() {
        NewEventDto dto = buildNewEventDto(category.getId(), LocalDateTime.now().plusDays(10));

        EventFullDto created = eventService.postNewEvent(initiator.getId(), dto);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getState()).isEqualTo(State.PENDING);
        assertThat(created.getConfirmedRequests()).isZero();
        assertThat(created.getViews()).isZero();

        Event saved = eventRepository.findById(created.getId()).orElseThrow();
        assertThat(saved.getInitiator().getId()).isEqualTo(initiator.getId());
        assertThat(saved.getCategory().getId()).isEqualTo(category.getId());
    }

    @Test
    void postNewEvent_eventDateTooSoon_shouldThrowConflict() {
        NewEventDto dto = buildNewEventDto(category.getId(), LocalDateTime.now().plusHours(1));

        assertThatThrownBy(() -> eventService.postNewEvent(initiator.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void postNewEvent_userNotFound_shouldThrowNotFound() {
        NewEventDto dto = buildNewEventDto(category.getId(), LocalDateTime.now().plusDays(10));

        assertThatThrownBy(() -> eventService.postNewEvent(999L, dto))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void postNewEvent_categoryNotFound_shouldThrowNotFound() {
        NewEventDto dto = buildNewEventDto(999L, LocalDateTime.now().plusDays(10));

        assertThatThrownBy(() -> eventService.postNewEvent(initiator.getId(), dto))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getAllEventsByUserId_shouldReturnOnlyUserEvents() {
        saveEvent("A", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));
        saveEvent("B", initiator, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(6));
        saveEvent("C", otherUser, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(7));

        List<EventShortDto> result = eventService.getAllEventsByUserId(initiator.getId(), 0, 10);

        assertThat(result).hasSize(2);
        assertThat(result).extracting(EventShortDto::getTitle)
                .containsExactlyInAnyOrder("A", "B");
    }

    @Test
    void getAllEventsByUserId_userNotFound_shouldThrowNotFound() {
        assertThatThrownBy(() -> eventService.getAllEventsByUserId(999L, 0, 10))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getEventByUserAndEventIds_shouldReturn() {
        Event saved = saveEvent("A", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));

        EventFullDto result = eventService.getEventByUserAndEventIds(initiator.getId(), saved.getId());

        assertThat(result.getId()).isEqualTo(saved.getId());
        assertThat(result.getTitle()).isEqualTo("A");
    }

    @Test
    void getEventByUserAndEventIds_otherUser_shouldThrowNotFound() {
        Event saved = saveEvent("A", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));

        assertThatThrownBy(() -> eventService.getEventByUserAndEventIds(otherUser.getId(), saved.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void patchEventByUser_shouldUpdateFields() {
        Event saved = saveEvent("Старое", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventUserRequest dto = new UpdateEventUserRequest();
        dto.setTitle("Новое");
        dto.setPaid(true);

        EventFullDto updated = eventService.patchEventByUser(initiator.getId(), saved.getId(), dto);

        assertThat(updated.getTitle()).isEqualTo("Новое");
        assertThat(updated.getPaid()).isTrue();
    }

    @Test
    void patchEventByUser_publishedEvent_shouldThrowConflict() {
        Event saved = saveEvent("Событие", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventUserRequest dto = new UpdateEventUserRequest();
        dto.setTitle("Новое");

        assertThatThrownBy(() -> eventService.patchEventByUser(initiator.getId(), saved.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void patchEventByUser_eventDateTooSoon_shouldThrowConflict() {
        Event saved = saveEvent("Событие", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventUserRequest dto = new UpdateEventUserRequest();
        dto.setEventDate(LocalDateTime.now().plusHours(1));

        assertThatThrownBy(() -> eventService.patchEventByUser(initiator.getId(), saved.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void patchEventByUser_sendToReview_shouldSetPending() {
        Event saved = saveEvent("Событие", initiator, category, State.CANCELED, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventUserRequest dto = new UpdateEventUserRequest();
        dto.setStateAction(StateAction.SEND_TO_REVIEW);

        EventFullDto updated = eventService.patchEventByUser(initiator.getId(), saved.getId(), dto);

        assertThat(updated.getState()).isEqualTo(State.PENDING);
    }

    @Test
    void patchEventByUser_cancelReview_shouldSetCanceled() {
        Event saved = saveEvent("Событие", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventUserRequest dto = new UpdateEventUserRequest();
        dto.setStateAction(StateAction.CANCEL_REVIEW);

        EventFullDto updated = eventService.patchEventByUser(initiator.getId(), saved.getId(), dto);

        assertThat(updated.getState()).isEqualTo(State.CANCELED);
    }

    @Test
    void getAllEventsByParams_withoutFilters_shouldReturnAll() {
        saveEvent("A", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));
        saveEvent("B", initiator, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(6));

        List<EventFullDto> result = eventService.getAllEventsByParams(
                null, null, null, null, null, 0, 10);

        assertThat(result).hasSize(2);
    }

    @Test
    void getAllEventsByParams_withStatesFilter_shouldReturnFiltered() {
        saveEvent("P", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));
        saveEvent("Pub", initiator, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(6));
        saveEvent("C", initiator, category, State.CANCELED, 0, LocalDateTime.now().plusDays(7));

        List<EventFullDto> result = eventService.getAllEventsByParams(
                null, List.of(State.PUBLISHED), null, null, null, 0, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("Pub");
    }

    @Test
    void getAllEventsByParams_withUsersFilter_shouldReturnFiltered() {
        saveEvent("A", initiator, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(5));
        saveEvent("B", otherUser, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(6));

        List<EventFullDto> result = eventService.getAllEventsByParams(
                List.of(initiator.getId()), null, null, null, null, 0, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("A");
    }

    @Test
    void patchEvent_publish_shouldSetPublishedState() {
        Event saved = saveEvent("Событие", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventAdminRequest dto = new UpdateEventAdminRequest();
        dto.setStateAction(StateAction.PUBLISH_EVENT);

        EventFullDto updated = eventService.patchEvent(saved.getId(), dto);

        assertThat(updated.getState()).isEqualTo(State.PUBLISHED);
        assertThat(updated.getPublishedOn()).isNotNull();
    }

    @Test
    void patchEvent_publishWhenNotPending_shouldThrowConflict() {
        Event saved = saveEvent("Событие", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventAdminRequest dto = new UpdateEventAdminRequest();
        dto.setStateAction(StateAction.PUBLISH_EVENT);

        assertThatThrownBy(() -> eventService.patchEvent(saved.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void patchEvent_rejectWhenPublished_shouldThrowConflict() {
        Event saved = saveEvent("Событие", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventAdminRequest dto = new UpdateEventAdminRequest();
        dto.setStateAction(StateAction.REJECT_EVENT);

        assertThatThrownBy(() -> eventService.patchEvent(saved.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void patchEvent_rejectWhenPending_shouldSetCanceled() {
        Event saved = saveEvent("Событие", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        UpdateEventAdminRequest dto = new UpdateEventAdminRequest();
        dto.setStateAction(StateAction.REJECT_EVENT);

        EventFullDto updated = eventService.patchEvent(saved.getId(), dto);

        assertThat(updated.getState()).isEqualTo(State.CANCELED);
    }

    @Test
    void patchEvent_notFound_shouldThrowNotFound() {
        UpdateEventAdminRequest dto = new UpdateEventAdminRequest();
        dto.setStateAction(StateAction.PUBLISH_EVENT);

        assertThatThrownBy(() -> eventService.patchEvent(999L, dto))
                .isInstanceOf(NotFoundException.class);
    }

    // ==================== PUBLIC ====================

    @Test
    void getAllEventsByFilters_shouldReturnOnlyPublished() {
        saveEvent("P", initiator, category, State.PENDING, 0, LocalDateTime.now().plusDays(5));
        saveEvent("Pub", initiator, category, State.PUBLISHED, 0, LocalDateTime.now().plusDays(6));

        List<EventShortDto> result = eventService.getAllEventsByFilters(
                null, null, null, null, null, null, null, 0, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("Pub");
    }

    @Test
    void getAllEventsByFilters_textFilter_shouldMatchAnnotationOrDescription() {
        saveEvent("Дрель аккумуляторная", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));
        saveEvent("Молоток", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(6));

        List<EventShortDto> result = eventService.getAllEventsByFilters(
                "дрель", null, null, null, null, null, null, 0, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).contains("Дрель");
    }

    @Test
    void getAllEventsByFilters_rangeStartAfterRangeEnd_shouldThrowValidation() {
        LocalDateTime start = LocalDateTime.now().plusDays(10);
        LocalDateTime end = LocalDateTime.now().plusDays(1);

        assertThatThrownBy(() -> eventService.getAllEventsByFilters(
                null, null, null, start, end, null, null, 0, 10))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void getAllEventsByFilters_onlyAvailable_shouldExcludeFullEvents() {
        Event free = saveEvent("Free", initiator, category, State.PUBLISHED, 1,
                LocalDateTime.now().plusDays(5));
        Event full = saveEvent("Full", initiator, category, State.PUBLISHED, 1,
                LocalDateTime.now().plusDays(6));
        Event unlimited = saveEvent("Unlimited", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(7));

        Request confirmed = new Request();
        confirmed.setCreated(LocalDateTime.now());
        confirmed.setEvent(full);
        confirmed.setRequester(otherUser);
        confirmed.setStatus(Status.CONFIRMED);
        requestRepository.save(confirmed);

        List<EventShortDto> result = eventService.getAllEventsByFilters(
                null, null, null, null, null, true, null, 0, 10);

        assertThat(result).extracting(EventShortDto::getTitle)
                .containsExactlyInAnyOrder("Free", "Unlimited");
    }

    @Test
    void getAllEventsByFilters_sortByViews_shouldOrderDesc() {
        Event first = saveEvent("A", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));
        Event second = saveEvent("B", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(6));

        when(statsClient.getStats(any(), any(), anyList(), anyBoolean()))
                .thenReturn(List.of(
                        new ViewStatsDto("ewm-main-service", "/events/" + first.getId(), 10L),
                        new ViewStatsDto("ewm-main-service", "/events/" + second.getId(), 100L)
                ));

        List<EventShortDto> result = eventService.getAllEventsByFilters(
                null, null, null, null, null, null, "VIEWS", 0, 10);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getTitle()).isEqualTo("B");
        assertThat(result.get(1).getTitle()).isEqualTo("A");
    }

    @Test
    void getEventById_published_shouldReturnAndSendHit() {
        Event saved = saveEvent("Опубликованное", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        EventFullDto result = eventService.getEventById(saved.getId());

        assertThat(result.getId()).isEqualTo(saved.getId());
        verify(statsClient, times(1)).hit(any(EndpointHitDto.class));
    }

    @Test
    void getEventById_notPublished_shouldThrowNotFound() {
        Event saved = saveEvent("Pending", initiator, category, State.PENDING, 0,
                LocalDateTime.now().plusDays(5));

        assertThatThrownBy(() -> eventService.getEventById(saved.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getEventById_notFound_shouldThrowNotFound() {
        assertThatThrownBy(() -> eventService.getEventById(999L))
                .isInstanceOf(NotFoundException.class);
    }

    // ==================== DELEGATION ====================

    @Test
    void getEventRequests_shouldDelegateToRequestService() {
        Event saved = saveEvent("Событие", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        when(requestService.getEventRequests(initiator.getId(), saved.getId()))
                .thenReturn(List.of());

        eventService.getEventRequests(initiator.getId(), saved.getId());

        verify(requestService, times(1)).getEventRequests(initiator.getId(), saved.getId());
    }

    @Test
    void updateRequestStatus_shouldDelegateToRequestService() {
        Event saved = saveEvent("Событие", initiator, category, State.PUBLISHED, 0,
                LocalDateTime.now().plusDays(5));

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(1L));
        dto.setStatus(Status.CONFIRMED);

        when(requestService.changeRequestStatus(initiator.getId(), saved.getId(), dto))
                .thenReturn(new EventRequestStatusUpdateResult());

        eventService.updateRequestStatus(initiator.getId(), saved.getId(), dto);

        verify(requestService, times(1)).changeRequestStatus(initiator.getId(), saved.getId(), dto);
    }
}