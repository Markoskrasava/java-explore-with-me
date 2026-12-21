package ru.practicum.request;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.MainServiceApplication;
import ru.practicum.category.CategoryRepository;
import ru.practicum.category.model.Category;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.dto.State;
import ru.practicum.event.model.Event;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.request.dto.EventRequestStatusUpdateRequest;
import ru.practicum.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.request.dto.ParticipationRequestDto;
import ru.practicum.request.service.RequestService;
import ru.practicum.user.UserRepository;
import ru.practicum.user.model.User;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = MainServiceApplication.class)
@ActiveProfiles("test")
@Transactional
class RequestServiceImplTest {

    @Autowired
    private RequestService requestService;

    @Autowired
    private RequestRepository requestRepository;

    @Autowired
    private EventsRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    private User initiator;
    private User requester;
    private Event event;
    private Category category;

    @BeforeEach
    void setUp() {
        initiator = saveUser("Инициатор", "initiator@test.com");
        requester = saveUser("Арендатор", "requester@test.com");
        category = saveCategory("Категория");

        event = saveEvent("Событие", initiator, category, State.PUBLISHED, 2, 1);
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

    private Event saveEvent(String title, User initiator, Category category,
                            State state, Integer limit, Integer requestModeration) {
        Event event = new Event();
        event.setAnnotation("Аннотация события " + title);
        event.setDescription("Описание события " + title);
        event.setTitle(title);
        event.setEventDate(LocalDateTime.now().plusDays(10));
        event.setCreatedOn(LocalDateTime.now());
        event.setPaid(false);
        event.setParticipantLimit(limit);
        event.setRequestModeration(requestModeration == 1);
        event.setState(state);
        event.setInitiator(initiator);
        event.setCategory(category);
        event.setLat(55.75);
        event.setLon(37.62);
        return eventRepository.save(event);
    }

    @Test
    void postNewRequest_shouldCreatePendingRequest() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        assertThat(created.getId()).isNotNull();
        assertThat(created.getStatus()).isEqualTo(Status.PENDING);
        assertThat(created.getRequester()).isEqualTo(requester.getId());
        assertThat(created.getEvent()).isEqualTo(event.getId());
    }

    @Test
    void postNewRequest_withoutModeration_shouldCreateConfirmedRequest() {
        Event noModerationEvent = saveEvent("Без модерации", initiator, category, State.PUBLISHED, 0, 0);

        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), noModerationEvent.getId());

        assertThat(created.getStatus()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    void postNewRequest_whenUserNotFound_shouldThrowNotFoundException() {
        assertThatThrownBy(() -> requestService.postNewRequest(999L, event.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void postNewRequest_whenEventNotFound_shouldThrowNotFoundException() {
        assertThatThrownBy(() -> requestService.postNewRequest(requester.getId(), 999L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void postNewRequest_whenInitiator_shouldThrowConflictException() {
        assertThatThrownBy(() -> requestService.postNewRequest(initiator.getId(), event.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void postNewRequest_whenEventNotPublished_shouldThrowConflictException() {
        Event pendingEvent = saveEvent("В ожидании", initiator, category, State.PENDING, 0, 1);

        assertThatThrownBy(() -> requestService.postNewRequest(requester.getId(), pendingEvent.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void postNewRequest_whenDuplicate_shouldThrowConflictException() {
        requestService.postNewRequest(requester.getId(), event.getId());

        assertThatThrownBy(() -> requestService.postNewRequest(requester.getId(), event.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void postNewRequest_whenLimitReached_shouldThrowConflictException() {
        Event limitedEvent = saveEvent("Лимит", initiator, category, State.PUBLISHED, 1, 0);

        requestService.postNewRequest(requester.getId(), limitedEvent.getId());

        User anotherUser = saveUser("Третий", "third@test.com");
        assertThatThrownBy(() -> requestService.postNewRequest(anotherUser.getId(), limitedEvent.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void changeRequestStatus_confirm_shouldReturnConfirmed() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(created.getId()));
        dto.setStatus(Status.CONFIRMED);

        EventRequestStatusUpdateResult result = requestService.changeRequestStatus(
                initiator.getId(), event.getId(), dto);

        assertThat(result.getConfirmedRequests()).hasSize(1);
        assertThat(result.getRejectedRequests()).isEmpty();
        assertThat(result.getConfirmedRequests().get(0).getStatus()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    void changeRequestStatus_reject_shouldReturnRejected() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(created.getId()));
        dto.setStatus(Status.REJECTED);

        EventRequestStatusUpdateResult result = requestService.changeRequestStatus(
                initiator.getId(), event.getId(), dto);

        assertThat(result.getRejectedRequests()).hasSize(1);
        assertThat(result.getConfirmedRequests()).isEmpty();
        assertThat(result.getRejectedRequests().get(0).getStatus()).isEqualTo(Status.REJECTED);
    }

    @Test
    void changeRequestStatus_autoRejectOtherRequests_shouldRejectRemaining() {
        Event limitEvent = saveEvent("Лимит 1", initiator, category, State.PUBLISHED, 1, 1);

        ParticipationRequestDto first = requestService.postNewRequest(requester.getId(), limitEvent.getId());
        User another = saveUser("Второй", "second@test.com");
        ParticipationRequestDto second = requestService.postNewRequest(another.getId(), limitEvent.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(first.getId()));
        dto.setStatus(Status.CONFIRMED);

        EventRequestStatusUpdateResult result = requestService.changeRequestStatus(
                initiator.getId(), limitEvent.getId(), dto);

        assertThat(result.getConfirmedRequests()).hasSize(1);
        assertThat(result.getRejectedRequests()).hasSize(1);
        assertThat(result.getRejectedRequests().get(0).getId()).isEqualTo(second.getId());
        assertThat(result.getRejectedRequests().get(0).getStatus()).isEqualTo(Status.REJECTED);
    }

    @Test
    void changeRequestStatus_whenNotInitiator_shouldThrowNotFoundException() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(created.getId()));
        dto.setStatus(Status.CONFIRMED);

        assertThatThrownBy(() -> requestService.changeRequestStatus(
                requester.getId(), event.getId(), dto))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void changeRequestStatus_whenModerationDisabled_shouldThrowConflictException() {
        Event noModerationEvent = saveEvent("Без модерации", initiator, category, State.PUBLISHED, 0, 0);
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), noModerationEvent.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(created.getId()));
        dto.setStatus(Status.REJECTED);

        assertThatThrownBy(() -> requestService.changeRequestStatus(
                initiator.getId(), noModerationEvent.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void changeRequestStatus_whenRequestNotPending_shouldThrowConflictException() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        EventRequestStatusUpdateRequest confirmDto = new EventRequestStatusUpdateRequest();
        confirmDto.setRequestIds(List.of(created.getId()));
        confirmDto.setStatus(Status.CONFIRMED);
        requestService.changeRequestStatus(initiator.getId(), event.getId(), confirmDto);

        EventRequestStatusUpdateRequest rejectDto = new EventRequestStatusUpdateRequest();
        rejectDto.setRequestIds(List.of(created.getId()));
        rejectDto.setStatus(Status.REJECTED);

        assertThatThrownBy(() -> requestService.changeRequestStatus(
                initiator.getId(), event.getId(), rejectDto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void changeRequestStatus_whenLimitExceeded_shouldThrowConflictException() {
        Event limitEvent = saveEvent("Лимит 1", initiator, category, State.PUBLISHED, 1, 1);

        ParticipationRequestDto first = requestService.postNewRequest(requester.getId(), limitEvent.getId());
        User another = saveUser("Второй", "second@test.com");
        ParticipationRequestDto second = requestService.postNewRequest(another.getId(), limitEvent.getId());

        EventRequestStatusUpdateRequest dto = new EventRequestStatusUpdateRequest();
        dto.setRequestIds(List.of(first.getId(), second.getId()));
        dto.setStatus(Status.CONFIRMED);

        assertThatThrownBy(() -> requestService.changeRequestStatus(
                initiator.getId(), limitEvent.getId(), dto))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getUserRequests_shouldReturnList() {
        ParticipationRequestDto first = requestService.postNewRequest(requester.getId(), event.getId());

        Event secondEvent = saveEvent("Второе", initiator, category, State.PUBLISHED, 0, 0);
        ParticipationRequestDto second = requestService.postNewRequest(requester.getId(), secondEvent.getId());

        List<ParticipationRequestDto> result = requestService.getUserRequests(requester.getId());

        assertThat(result).hasSize(2);
        assertThat(result).extracting(ParticipationRequestDto::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
    }

    @Test
    void getUserRequests_whenUserNotFound_shouldThrowNotFoundException() {
        assertThatThrownBy(() -> requestService.getUserRequests(999L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancelRequest_shouldCancel() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        ParticipationRequestDto canceled = requestService.cancelRequest(requester.getId(), created.getId());

        assertThat(canceled.getId()).isEqualTo(created.getId());
        assertThat(canceled.getStatus()).isEqualTo(Status.CANCELED);
    }

    @Test
    void cancelRequest_whenNotOwner_shouldThrowNotFoundException() {
        ParticipationRequestDto created = requestService.postNewRequest(requester.getId(), event.getId());

        assertThatThrownBy(() -> requestService.cancelRequest(initiator.getId(), created.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancelRequest_whenNotFound_shouldThrowNotFoundException() {
        assertThatThrownBy(() -> requestService.cancelRequest(requester.getId(), 999L))
                .isInstanceOf(NotFoundException.class);
    }
}