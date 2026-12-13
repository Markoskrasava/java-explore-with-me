package ru.practicum.compilation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.client.StatsClient;
import ru.practicum.compilation.dto.CompilationDto;
import ru.practicum.compilation.dto.NewCompilationDto;
import ru.practicum.compilation.model.Compilation;
import ru.practicum.dto.ViewStatsDto;
import ru.practicum.event.EventMapper;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.model.Event;
import ru.practicum.request.RequestRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
@Component
public class CompilationMapper {
    private final EventsRepository eventsRepository;
    private final EventMapper eventMapper;
    private final StatsClient statsClient;
    private final RequestRepository requestRepository;

    public Compilation toCompilation(NewCompilationDto dto) {
        Compilation compilation = new Compilation();
        compilation.setPinned(dto.getPinned() != null ? dto.getPinned() : false);
        compilation.setTitle(dto.getTitle());

        if (dto.getEvents() == null || dto.getEvents().isEmpty()) {
            compilation.setEvents(new ArrayList<>());
        } else {
            compilation.setEvents(eventsRepository.findAllById(dto.getEvents()));
        }
        return compilation;
    }

    public CompilationDto toCompilationDto(Compilation compilation) {
        CompilationDto compilationDto = new CompilationDto();
        compilationDto.setId(compilation.getId());
        compilationDto.setPinned(compilation.getPinned());
        compilationDto.setTitle(compilation.getTitle());

        List<Event> events = compilation.getEvents();
        if (events == null || events.isEmpty()) {
            compilationDto.setEvents(List.of());
            return compilationDto;
        }

        Map<Long, Long> views = getViewsBatch(events);
        Map<Long, Long> confirmed = getConfirmedBatch(events);

        compilationDto.setEvents(events.stream()
                .map(event -> {
                    var dto = eventMapper.toEventShortDto(event);
                    dto.setViews(views.getOrDefault(event.getId(), 0L));
                    dto.setConfirmedRequests(confirmed.getOrDefault(event.getId(), 0L));
                    return dto;
                })
                .toList());

        return compilationDto;
    }

    private Map<Long, Long> getViewsBatch(List<Event> events) {
        List<String> uris = events.stream().map(e -> "/events/" + e.getId()).toList();
        try {
            List<ViewStatsDto> stats = statsClient.getStats(
                    LocalDateTime.of(2000, 1, 1, 0, 0),
                    LocalDateTime.now().plusSeconds(1),
                    uris,
                    true
            );
            return stats.stream().collect(Collectors.toMap(
                    s -> Long.parseLong(s.getUri().replace("/events/", "")),
                    ViewStatsDto::getHits
            ));
        } catch (Exception e) {
            log.warn("Не удалось получить статистику для подборки", e);
            return Map.of();
        }
    }

    private Map<Long, Long> getConfirmedBatch(List<Event> events) {
        List<Long> ids = events.stream().map(Event::getId).toList();
        return requestRepository.countConfirmedByEventIds(ids).stream()
                .collect(Collectors.toMap(
                        row -> (Long) row[0],
                        row -> (Long) row[1]
                ));
    }
}
