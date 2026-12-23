package ru.practicum.comment.service;

import ru.practicum.comment.dto.CommentDto;
import ru.practicum.comment.dto.NewCommentDto;
import ru.practicum.comment.dto.UpdateCommentRequest;

import java.util.List;

public interface CommentService {

    CommentDto postComment(Long userId, Long eventId, NewCommentDto dto);

    CommentDto patchComment(Long userId, Long commentId, UpdateCommentRequest dto);

    void deleteComment(Long userId, Long commentId);

    CommentDto getComment(Long commentId);

    List<CommentDto> getCommentsByEvent(Long eventId, Integer from, Integer size);

    List<CommentDto> getCommentsByUser(Long userId, Integer from, Integer size);
}
