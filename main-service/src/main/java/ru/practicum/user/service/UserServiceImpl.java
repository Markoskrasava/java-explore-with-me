package ru.practicum.user.service;

import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import ru.practicum.compilation.CompilationRepository;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.model.Event;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.request.RequestRepository;
import ru.practicum.user.UserMapper;
import ru.practicum.user.UserRepository;
import ru.practicum.user.dto.NewUserRequest;
import ru.practicum.user.dto.UserDto;
import ru.practicum.user.model.User;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final CompilationRepository compilationRepository;
    private final RequestRepository requestRepository;
    private final EventsRepository eventsRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Override
    @Transactional
    public UserDto saveUser(NewUserRequest newUserRequest) {
        if (userRepository.existsByEmail(newUserRequest.getEmail())) {
            log.warn("Попытка создать пользователя с существующим email={}", newUserRequest.getEmail());
            throw new ConflictException("Пользователь с email=" + newUserRequest.getEmail() + " уже существует");
        }

        User user = userMapper.toUser(newUserRequest);
        User saved = userRepository.save(user);
        log.info("Создан пользователь: id={}, email={}", saved.getId(), saved.getEmail());
        return userMapper.toUserDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDto> getUsers(List<Long> ids, Integer from, Integer size) {
        Pageable pageable = PageRequest.of(from / size, size);

        Page<User> page;
        if (ids == null || ids.isEmpty()) {
            page = userRepository.findAll(pageable);
        } else {
            page = userRepository.findAllByIdIn(ids, pageable);
        }

        return page.getContent().stream()
                .map(userMapper::toUserDto)
                .toList();
    }

    @Override
    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));

        List<Event> events = eventsRepository.findAllByInitiatorId(userId);

        if (!events.isEmpty()) {
            List<Long> eventIds = events.stream().map(Event::getId).toList();

            requestRepository.deleteAllByEventIdIn(eventIds);

            compilationRepository.deleteEventLinksByEventIds(eventIds);

            eventsRepository.deleteAll(events);
        }

        requestRepository.deleteAllByRequesterId(userId);

        userRepository.delete(user);
        log.info("Удалён пользователь: id={}, вместе с {} событиями и связанными заявками",
                userId, events.size());
    }
}
