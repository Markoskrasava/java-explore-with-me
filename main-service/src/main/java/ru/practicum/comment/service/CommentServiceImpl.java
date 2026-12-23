package ru.practicum.comment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.comment.Comment;
import ru.practicum.comment.CommentMapper;
import ru.practicum.comment.CommentRepository;
import ru.practicum.comment.dto.CommentDto;
import ru.practicum.comment.dto.NewCommentDto;
import ru.practicum.comment.dto.UpdateCommentRequest;
import ru.practicum.event.EventsRepository;
import ru.practicum.event.dto.State;
import ru.practicum.event.model.Event;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.exception.ValidationException;
import ru.practicum.user.UserRepository;
import ru.practicum.user.model.User;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final EventsRepository eventRepository;
    private final CommentMapper commentMapper;

    @Override
    @Transactional
    public CommentDto postComment(Long userId, Long eventId, NewCommentDto dto) {
        User author = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие с id=" + eventId + " не найдено"));

        if (event.getState() != State.PUBLISHED) {
            throw new ConflictException("Нельзя комментировать неопубликованное событие");
        }

        Comment comment = commentMapper.toComment(dto);
        comment.setEvent(event);
        comment.setAuthor(author);
        comment.setCreated(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));

        Comment saved = commentRepository.save(comment);
        log.info("Создан комментарий: id={}, eventId={}, authorId={}", saved.getId(), eventId, userId);

        Comment withDetails = commentRepository.findByIdWithDetails(saved.getId())
                .orElse(saved);
        return commentMapper.toDto(withDetails);
    }

    @Override
    @Transactional
    public CommentDto patchComment(Long userId, Long commentId, UpdateCommentRequest dto) {
        Comment comment = commentRepository.findByIdAndAuthorIdWithDetails(commentId, userId)
                .orElseThrow(() -> new NotFoundException("Комментарий с id=" + commentId + " не найден"));

        comment.setText(dto.getText());
        Comment saved = commentRepository.save(comment);
        log.info("Обновлён комментарий: id={}", saved.getId());
        return commentMapper.toDto(saved);
    }

    @Override
    @Transactional
    public void deleteComment(Long userId, Long commentId) {
        Comment comment = commentRepository.findByIdAndAuthorId(commentId, userId)
                .orElseThrow(() -> new NotFoundException("Комментарий с id=" + commentId + " не найден"));

        commentRepository.delete(comment);
        log.info("Удалён комментарий: id={}", commentId);
    }

    @Override
    @Transactional(readOnly = true)
    public CommentDto getComment(Long commentId) {
        Comment comment = commentRepository.findByIdWithDetails(commentId)
                .orElseThrow(() -> new NotFoundException("Комментарий с id=" + commentId + " не найден"));

        return commentMapper.toDto(comment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommentDto> getCommentsByEvent(Long eventId, Integer from, Integer size) {
        validatePagination(from, size);

        if (!eventRepository.existsById(eventId)) {
            throw new NotFoundException("Событие с id=" + eventId + " не найдено");
        }

        int pageSize = (int) Math.min((long) from + size, Integer.MAX_VALUE);
        Pageable pageable = PageRequest.of(0, pageSize,
                Sort.by(Sort.Direction.DESC, "created", "id"));
        Page<Comment> page = commentRepository.findAllByEventId(eventId, pageable);

        List<Comment> content = page.getContent();
        int start = Math.min(from, content.size());
        int end = (int) Math.min((long) start + size, content.size());

        return content.subList(start, end).stream()
                .map(commentMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommentDto> getCommentsByUser(Long userId, Integer from, Integer size) {
        validatePagination(from, size);

        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }

        int pageSize = (int) Math.min((long) from + size, Integer.MAX_VALUE);
        Pageable pageable = PageRequest.of(0, pageSize,
                Sort.by(Sort.Direction.DESC, "created", "id"));
        Page<Comment> page = commentRepository.findAllByAuthorId(userId, pageable);

        List<Comment> content = page.getContent();
        int start = Math.min(from, content.size());
        int end = (int) Math.min((long) start + size, content.size());

        return content.subList(start, end).stream()
                .map(commentMapper::toDto)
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
}