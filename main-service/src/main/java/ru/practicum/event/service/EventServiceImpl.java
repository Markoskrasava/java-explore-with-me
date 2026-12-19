package ru.practicum.event.service;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.category.CategoryRepository;
import ru.practicum.category.model.Category;
import ru.practicum.client.StatsClient;
import ru.practicum.dto.EndpointHitDto;
import ru.practicum.dto.ViewStatsDto;
import ru.practicum.event.EventMapper;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.dto.*;
import ru.practicum.event.model.Event;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.exception.ValidationException;
import ru.practicum.request.RequestRepository;
import ru.practicum.request.Status;
import ru.practicum.request.dto.EventRequestStatusUpdateRequest;
import ru.practicum.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.request.dto.ParticipationRequestDto;
import ru.practicum.request.model.Request;
import ru.practicum.request.service.RequestService;
import ru.practicum.user.UserRepository;
import ru.practicum.user.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventServiceImpl implements EventService {

    private final EventsRepository eventRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final RequestRepository requestRepository;
    private final EventMapper eventMapper;
    private final StatsClient statsClient;
    private final RequestService requestService;

    @Override
    @Transactional
    public EventFullDto postNewEvent(Long userId, NewEventDto newEventDto) {
        User initiator = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));

        Category category = categoryRepository.findById(newEventDto.getCategory())
                .orElseThrow(() -> new NotFoundException("Категория с id=" + newEventDto.getCategory() + " не найдена"));

        if (newEventDto.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new ValidationException("Дата события должна быть не раньше, чем через два часа от текущего момента");
        }

        Event event = eventMapper.toEvent(newEventDto);
        event.setInitiator(initiator);
        event.setCategory(category);
        event.setCreatedOn(LocalDateTime.now());
        event.setState(State.PENDING);

        Event saved = eventRepository.save(event);
        log.info("Создано событие: id={}, initiator={}", saved.getId(), userId);

        EventFullDto dto = eventMapper.toEventFullDto(saved);
        dto.setConfirmedRequests(0L);
        dto.setViews(0L);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventShortDto> getAllEventsByUserId(Long userId, Integer from, Integer size) {
        if (from == null || from < 0) {
            throw new ValidationException("Параметр from не может быть отрицательным");
        }
        if (size == null || size <= 0) {
            throw new ValidationException("Параметр size должен быть больше нуля");
        }
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }

        int pageSize = (int) Math.min((long) from + size, Integer.MAX_VALUE);
        Pageable pageable = PageRequest.of(0, pageSize, Sort.by("id"));
        List<Event> all = eventRepository.findAllByInitiatorId(userId, pageable).getContent();

        int start = Math.min(from, all.size());
        int end = (int) Math.min((long) start + size, all.size());
        List<Event> events = all.subList(start, end);

        return enrichShortDtos(events);
    }

    @Override
    @Transactional(readOnly = true)
    public EventFullDto getEventByUserAndEventIds(Long userId, Long eventId) {
        Event event = eventRepository.findByIdAndInitiatorId(eventId, userId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        return enrichFullDto(event);
    }

    @Override
    @Transactional
    public EventFullDto patchEventByUser(Long userId, Long eventId, UpdateEventUserRequest dto) {
        Event event = eventRepository.findByIdAndInitiatorId(eventId, userId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (event.getState() == State.PUBLISHED) {
            throw new ConflictException("Только события в состоянии ожидания или отмены могут быть изменены");
        }

        if (dto.getEventDate() != null) {
            LocalDateTime now = LocalDateTime.now();
            if (dto.getEventDate().isBefore(now)) {
                throw new ValidationException("Дата события не может быть в прошлом");
            }
            if (dto.getEventDate().isBefore(now.plusHours(2))) {
                throw new ConflictException("Дата события должна быть не раньше, чем через два часа от текущего момента");
            }
        }

        Category category = null;
        if (dto.getCategory() != null) {
            category = categoryRepository.findById(dto.getCategory())
                    .orElseThrow(() -> new NotFoundException("Категория с id=" + dto.getCategory() + " не найдена"));
        }

        eventMapper.updateFromUser(event, dto, category);

        if (dto.getStateAction() != null) {
            switch (dto.getStateAction()) {
                case SEND_TO_REVIEW -> event.setState(State.PENDING);
                case CANCEL_REVIEW -> event.setState(State.CANCELED);
                default -> throw new ConflictException(
                        "Недопустимый stateAction для пользователя: " + dto.getStateAction());
            }
        }

        Event saved = eventRepository.save(event);
        log.info("Обновлено событие пользователем: id={}", saved.getId());
        return enrichFullDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParticipationRequestDto> getEventRequests(Long userId, Long eventId) {
        return requestService.getEventRequests(userId, eventId);
    }

    @Override
    @Transactional
    public EventRequestStatusUpdateResult updateRequestStatus(
            Long userId, Long eventId, EventRequestStatusUpdateRequest dto) {
        return requestService.changeRequestStatus(userId, eventId, dto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventFullDto> getAllEventsByParams(List<Long> users, List<State> states, List<Long> categories,
                                                   LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                                   Integer from, Integer size) {
        if (from == null || from < 0) {
            throw new ValidationException("Параметр from не может быть отрицательным");
        }
        if (size == null || size <= 0) {
            throw new ValidationException("Параметр size должен быть больше нуля");
        }

        Specification<Event> spec = buildAdminSpec(users, states, categories, rangeStart, rangeEnd);

        int pageSize = (int) Math.min((long) from + size, Integer.MAX_VALUE);
        Pageable pageable = PageRequest.of(0, pageSize, Sort.by("id"));
        List<Event> all = eventRepository.findAll(spec, pageable).getContent();

        int start = Math.min(from, all.size());
        int end = (int) Math.min((long) start + size, all.size());
        List<Event> events = all.subList(start, end);

        return enrichFullDtos(events);
    }

    @Override
    @Transactional
    public EventFullDto patchEvent(Long eventId, UpdateEventAdminRequest dto) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (dto.getEventDate() != null && dto.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
            if (dto.getStateAction() == StateAction.PUBLISH_EVENT) {
                throw new ConflictException("Дата события должна быть не раньше, чем через час от текущего момента");
            }
            throw new ValidationException("Дата события должна быть не раньше, чем через час от текущего момента");
        }

        Category category = null;
        if (dto.getCategory() != null) {
            category = categoryRepository.findById(dto.getCategory())
                    .orElseThrow(() -> new NotFoundException("Категория с id=" + dto.getCategory() + " не найдена"));
        }

        eventMapper.updateFromAdmin(event, dto, category);

        if (dto.getStateAction() != null) {
            switch (dto.getStateAction()) {
                case PUBLISH_EVENT -> {
                    if (event.getState() != State.PENDING) {
                        throw new ConflictException(
                                "Событие можно опубликовать только если оно в состоянии ожидания публикации");
                    }
                    if (event.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
                        throw new ConflictException(
                                "Дата события должна быть не раньше, чем через час от момента публикации");
                    }
                    event.setState(State.PUBLISHED);
                    event.setPublishedOn(LocalDateTime.now());
                }
                case REJECT_EVENT -> {
                    if (event.getState() == State.PUBLISHED) {
                        throw new ConflictException("Нельзя отклонить уже опубликованное событие");
                    }
                    event.setState(State.CANCELED);
                }
                default -> throw new ConflictException(
                        "Недопустимый stateAction для админа: " + dto.getStateAction());
            }
        }

        Event saved = eventRepository.save(event);
        log.info("Обновлено событие админом: id={}", saved.getId());
        return enrichFullDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventShortDto> getAllEventsByFilters(String text, List<Long> categories, Boolean paid,
                                                     LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                                     Boolean onlyAvailable, String sort,
                                                     Integer from, Integer size, String ip) {
        if (from == null || from < 0) {
            throw new ValidationException("Параметр from не может быть отрицательным");
        }
        if (size == null || size <= 0) {
            throw new ValidationException("Параметр size должен быть больше нуля");
        }
        if (rangeStart != null && rangeEnd != null && rangeStart.isAfter(rangeEnd)) {
            throw new ValidationException("rangeStart не может быть позже rangeEnd");
        }
        if (rangeStart == null && rangeEnd == null) {
            rangeStart = LocalDateTime.now();
        }

        Specification<Event> spec = buildPublicSpec(text, categories, paid, rangeStart, rangeEnd, onlyAvailable);

        boolean sortByViews = "VIEWS".equalsIgnoreCase(sort);
        Sort dbSort = "EVENT_DATE".equalsIgnoreCase(sort)
                ? Sort.by(Sort.Direction.ASC, "eventDate", "id")
                : Sort.by("id");

        List<Event> events;
        if (!sortByViews) {
            int pageSize = (int) Math.min((long) from + size, Integer.MAX_VALUE);
            Pageable pageable = PageRequest.of(0, pageSize, dbSort);
            List<Event> all = eventRepository.findAll(spec, pageable).getContent();

            int start = Math.min(from, all.size());
            int end = (int) Math.min((long) start + size, all.size());
            events = all.subList(start, end);
        } else {
            events = eventRepository.findAll(spec, dbSort);

            Map<Long, Long> views = getViewsBatch(events);
            events = events.stream()
                    .sorted((a, b) -> {
                        int cmp = Long.compare(
                                views.getOrDefault(b.getId(), 0L),
                                views.getOrDefault(a.getId(), 0L));
                        return cmp != 0 ? cmp : Long.compare(a.getId(), b.getId());
                    })
                    .toList();

            int start = Math.min(from, events.size());
            int end = (int) Math.min((long) start + size, events.size());
            events = events.subList(start, end);
        }

        List<EventShortDto> dtos = enrichShortDtos(events);

        try {
            EndpointHitDto hit = new EndpointHitDto();
            hit.setApp("ewm-main-service");
            hit.setUri("/events");
            hit.setIp(ip);
            hit.setTimestamp(LocalDateTime.now());
            statsClient.hit(hit);
        } catch (Exception e) {
            log.warn("Не удалось отправить hit в stats-server", e);
        }

        return dtos;
    }

    @Override
    @Transactional(readOnly = true)
    public EventFullDto getEventById(Long eventId, String ip) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (event.getState() != State.PUBLISHED) {
            throw new NotFoundException("Событие с id=" + eventId + " не найдено");
        }

        try {
            EndpointHitDto hit = new EndpointHitDto();
            hit.setApp("ewm-main-service");
            hit.setUri("/events/" + eventId);
            hit.setIp(ip);
            hit.setTimestamp(LocalDateTime.now());
            statsClient.hit(hit);
        } catch (Exception e) {
            log.warn("Не удалось отправить hit в stats-server: {}", e.getMessage());
        }

        return enrichFullDto(event);
    }

    private List<EventShortDto> enrichShortDtos(List<Event> events) {
        if (events.isEmpty()) return List.of();
        Map<Long, Long> views = getViewsBatch(events);
        Map<Long, Long> confirmed = getConfirmedBatch(events);

        return events.stream()
                .map(event -> {
                    EventShortDto dto = eventMapper.toEventShortDto(event);
                    dto.setViews(views.getOrDefault(event.getId(), 0L));
                    dto.setConfirmedRequests(confirmed.getOrDefault(event.getId(), 0L));
                    return dto;
                })
                .toList();
    }

    private List<EventFullDto> enrichFullDtos(List<Event> events) {
        if (events.isEmpty()) return List.of();
        Map<Long, Long> views = getViewsBatch(events);
        Map<Long, Long> confirmed = getConfirmedBatch(events);

        return events.stream()
                .map(event -> {
                    EventFullDto dto = eventMapper.toEventFullDto(event);
                    dto.setViews(views.getOrDefault(event.getId(), 0L));
                    dto.setConfirmedRequests(confirmed.getOrDefault(event.getId(), 0L));
                    return dto;
                })
                .toList();
    }

    private EventFullDto enrichFullDto(Event event) {
        Map<Long, Long> views = getViewsBatch(List.of(event));
        Map<Long, Long> confirmed = getConfirmedBatch(List.of(event));

        EventFullDto dto = eventMapper.toEventFullDto(event);
        dto.setViews(views.getOrDefault(event.getId(), 0L));
        dto.setConfirmedRequests(confirmed.getOrDefault(event.getId(), 0L));
        return dto;
    }

    private Map<Long, Long> getConfirmedBatch(List<Event> events) {
        if (events.isEmpty()) return Map.of();
        List<Long> ids = events.stream().map(Event::getId).toList();
        return requestRepository.countConfirmedByEventIds(ids).stream()
                .collect(Collectors.toMap(
                        row -> (Long) row[0],
                        row -> (Long) row[1]
                ));
    }

    private Map<Long, Long> getViewsBatch(List<Event> events) {
        if (events.isEmpty()) return Map.of();
        List<String> uris = events.stream().map(e -> "/events/" + e.getId()).toList();
        try {
            List<ViewStatsDto> stats = statsClient.getStats(
                    LocalDateTime.of(2000, 1, 1, 0, 0),
                    LocalDateTime.now().plusYears(10),
                    uris,
                    true
            );
            return stats.stream()
                    .collect(Collectors.toMap(
                            s -> Long.parseLong(s.getUri().replace("/events/", "")),
                            ViewStatsDto::getHits
                    ));
        } catch (Exception e) {
            log.warn("Не удалось получить статистику: {}", e.getMessage());
            return Map.of();
        }
    }

    private Specification<Event> buildAdminSpec(List<Long> users, List<State> states,
                                                List<Long> categories, LocalDateTime rangeStart,
                                                LocalDateTime rangeEnd) {
        return (root, query, cb) -> {
            var predicates = cb.conjunction();
            if (users != null && !users.isEmpty()) {
                predicates = cb.and(predicates, root.get("initiator").get("id").in(users));
            }
            if (states != null && !states.isEmpty()) {
                predicates = cb.and(predicates, root.get("state").in(states));
            }
            if (categories != null && !categories.isEmpty()) {
                predicates = cb.and(predicates, root.get("category").get("id").in(categories));
            }
            if (rangeStart != null) {
                predicates = cb.and(predicates, cb.greaterThanOrEqualTo(root.get("eventDate"), rangeStart));
            }
            if (rangeEnd != null) {
                predicates = cb.and(predicates, cb.lessThanOrEqualTo(root.get("eventDate"), rangeEnd));
            }
            return predicates;
        };
    }

    private Specification<Event> buildPublicSpec(String text, List<Long> categories, Boolean paid,
                                                 LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                                 Boolean onlyAvailable) {
        return (root, query, cb) -> {
            var predicates = cb.conjunction();
            predicates = cb.and(predicates, cb.equal(root.get("state"), State.PUBLISHED));

            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.toLowerCase() + "%";
                predicates = cb.and(predicates, cb.or(
                        cb.like(cb.lower(root.get("annotation")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            if (categories != null && !categories.isEmpty()) {
                predicates = cb.and(predicates, root.get("category").get("id").in(categories));
            }
            if (paid != null) {
                predicates = cb.and(predicates, cb.equal(root.get("paid"), paid));
            }
            if (rangeStart != null) {
                predicates = cb.and(predicates, cb.greaterThanOrEqualTo(root.get("eventDate"), rangeStart));
            }
            if (rangeEnd != null) {
                predicates = cb.and(predicates, cb.lessThanOrEqualTo(root.get("eventDate"), rangeEnd));
            }

            if (Boolean.TRUE.equals(onlyAvailable)) {
                Subquery<Long> confirmedCount = query.subquery(Long.class);
                Root<Request> req = confirmedCount.from(Request.class);
                confirmedCount.select(cb.count(req))
                        .where(
                                cb.equal(req.get("event").get("id"), root.get("id")),
                                cb.equal(req.get("status"), Status.CONFIRMED)
                        );

                Expression<Long> limit = root.get("participantLimit").as(Long.class);
                predicates = cb.and(predicates, cb.or(
                        cb.equal(root.get("participantLimit"), 0),
                        cb.greaterThan(limit, confirmedCount)
                ));
            }

            return predicates;
        };
    }
}


