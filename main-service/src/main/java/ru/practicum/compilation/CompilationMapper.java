package ru.practicum.compilation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.practicum.compilation.dto.CompilationDto;
import ru.practicum.compilation.dto.NewCompilationDto;
import ru.practicum.compilation.model.Compilation;
import ru.practicum.event.EventMapper;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.model.Event;

import java.util.List;

@RequiredArgsConstructor
@Component
public class CompilationMapper {
    private final EventsRepository eventsRepository;
    private final EventMapper eventMapper;

    public Compilation toCompilation(NewCompilationDto dto) {
        Compilation compilation = new Compilation();
        compilation.setPinned(dto.getPinned() != null ? dto.getPinned() : false);
        compilation.setTitle(dto.getTitle());

        if (dto.getEvents() != null && !dto.getEvents().isEmpty()) {
            List<Event> events = eventsRepository.findAllById(dto.getEvents());
            compilation.setEvents(events);
        }
        return compilation;
    }

    public CompilationDto toCompilationDto(Compilation compilation) {
        CompilationDto compilationDto = new CompilationDto();
        compilationDto.setId(compilation.getId());
        compilationDto.setPinned(compilation.getPinned());
        compilationDto.setTitle(compilation.getTitle());

        if (compilation.getEvents() != null) {
            compilationDto.setEvents(compilation.getEvents().stream()
                    .map(eventMapper::toEventShortDto)
                    .toList());
        }
        return compilationDto;
    }
}
