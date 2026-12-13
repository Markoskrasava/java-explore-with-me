package ru.practicum.request.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.dto.State;
import ru.practicum.event.model.Event;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.request.RequestMapper;
import ru.practicum.request.RequestRepository;
import ru.practicum.request.Status;
import ru.practicum.request.dto.EventRequestStatusUpdateRequest;
import ru.practicum.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.request.dto.ParticipationRequestDto;
import ru.practicum.request.model.Request;
import ru.practicum.user.UserRepository;
import ru.practicum.user.model.User;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RequestServiceImpl implements RequestService {
    private final EventsRepository eventsRepository;
    private final UserRepository userRepository;
    private final RequestRepository requestRepository;
    private final RequestMapper requestMapper;

    @Override
    @Transactional
    public ParticipationRequestDto postNewRequest(Long userId, Long eventId) {
        Event event = eventsRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));

        if (event.getInitiator().getId().equals(userId)) {
            throw new ConflictException("Инициатор не может участвовать в своем собственном событии");
        }

        if (event.getState() != State.PUBLISHED) {
            throw new ConflictException("Нельзя участвовать в неопубликованном событии");
        }

        if (requestRepository.existsByRequesterIdAndEventId(userId, eventId)) {
            throw new ConflictException("Вы уже подали заявку на это событие");
        }

        Request request = new Request();
        request.setCreated(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
        request.setEvent(event);
        request.setRequester(user);

        boolean autoConfirm = !event.getRequestModeration() || event.getParticipantLimit() == 0;
        if (autoConfirm) {
            confirmBatch(event, List.of(request));
        } else {
            long confirmed = requestRepository.countByEventIdAndStatus(eventId, Status.CONFIRMED);
            if (event.getParticipantLimit() > 0 && confirmed >= event.getParticipantLimit()) {
                throw new ConflictException("Достигнут лимит участников для этого события");
            }
            request.setStatus(Status.PENDING);
        }

        Request saved = requestRepository.save(request);
        return requestMapper.toDto(saved);
    }

    @Override
    @Transactional
    public EventRequestStatusUpdateResult changeRequestStatus(
            Long userId, Long eventId, EventRequestStatusUpdateRequest dto) {

        Event event = eventsRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException("Событие с id=" + eventId + " не найдено");
        }

        if (!event.getRequestModeration()) {
            throw new ConflictException("Пре-модерация заявок отключена для этого события");
        }

        List<Request> requests = requestRepository.findAllById(dto.getRequestIds());

        if (requests.size() != dto.getRequestIds().size()) {
            throw new NotFoundException("Некоторые заявки не найдены");
        }

        for (Request request : requests) {
            if (!request.getEvent().getId().equals(eventId)) {
                throw new ConflictException("Заявка с id=" + request.getId() + " не принадлежит событию " + eventId);
            }
            if (request.getStatus() != Status.PENDING) {
                throw new ConflictException("Заявка с id=" + request.getId() + " уже обработана. Изменять статус можно только у PENDING");
            }
        }

        List<Request> confirmed = new ArrayList<>();
        List<Request> rejected = new ArrayList<>();

        if (dto.getStatus() == Status.CONFIRMED) {
            // тот же единый механизм, что и для авто-подтверждения
            ConfirmResult result = confirmBatch(event, requests);
            confirmed.addAll(result.confirmed());
            rejected.addAll(result.autoRejected());
        } else if (dto.getStatus() == Status.REJECTED) {
            for (Request request : requests) {
                request.setStatus(Status.REJECTED);
                rejected.add(request);
            }
        } else {
            throw new ConflictException("Недопустимый статус: " + dto.getStatus());
        }

        requestRepository.saveAll(confirmed);
        requestRepository.saveAll(rejected);

        EventRequestStatusUpdateResult result = new EventRequestStatusUpdateResult();
        result.setConfirmedRequests(confirmed.stream().map(requestMapper::toDto).toList());
        result.setRejectedRequests(rejected.stream().map(requestMapper::toDto).toList());
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }

        return requestRepository.findAllByRequesterId(userId).stream()
                .map(requestMapper::toDto)
                .toList();
    }

    @Override
    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        Request request = requestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Заявка с id=" + requestId + " не найдена"));

        if (!request.getRequester().getId().equals(userId)) {
            throw new NotFoundException("Заявка с id=" + requestId + " не найдена");
        }

        request.setStatus(Status.CANCELED);
        Request saved = requestRepository.save(request);

        return requestMapper.toDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParticipationRequestDto> getEventRequests(Long userId, Long eventId) {
        Event event = eventsRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException("Событие с id=" + eventId + " не найдено");
        }

        return requestRepository.findAllByEventId(eventId).stream()
                .map(requestMapper::toDto)
                .toList();
    }

    private ConfirmResult confirmBatch(Event event, List<Request> toConfirm) {
        long limit = event.getParticipantLimit();
        if (limit == 0) {
            for (Request r : toConfirm) {
                r.setStatus(Status.CONFIRMED);
            }
            return new ConfirmResult(toConfirm, List.of());
        }

        long alreadyConfirmed = requestRepository.countByEventIdAndStatus(event.getId(), Status.CONFIRMED);
        if (alreadyConfirmed + toConfirm.size() > limit) {
            throw new ConflictException("Достигнут лимит участников для этого события");
        }

        for (Request r : toConfirm) {
            r.setStatus(Status.CONFIRMED);
        }

        List<Request> autoRejected = new ArrayList<>();
        if (alreadyConfirmed + toConfirm.size() == limit) {
            Set<Long> justConfirmedIds = toConfirm.stream()
                    .map(Request::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            for (Request r : requestRepository.findAllByEventIdAndStatus(event.getId(), Status.PENDING)) {
                if (!justConfirmedIds.contains(r.getId())) {
                    r.setStatus(Status.REJECTED);
                    autoRejected.add(r);
                }
            }
        }
        return new ConfirmResult(toConfirm, autoRejected);
    }

    private record ConfirmResult(List<Request> confirmed, List<Request> autoRejected) {}
}


