package ru.practicum.comment.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.practicum.comment.dto.CommentDto;
import ru.practicum.comment.dto.NewCommentDto;
import ru.practicum.comment.dto.UpdateCommentRequest;
import ru.practicum.comment.service.CommentService;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("user/{userId}")
public class PrivateCommentController {

    private final CommentService commentService;

    @PostMapping("event/{eventId}/comment")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentDto postComment(@Valid @RequestBody NewCommentDto newCommentDto, @PathVariable Long userId, @PathVariable Long eventId) {
        return commentService.postComment(userId, eventId, newCommentDto);
    }

    @PatchMapping("comments/{commentId}")
    public CommentDto patchComment(@Valid @RequestBody UpdateCommentRequest updateCommentRequest, @PathVariable Long commentId, @PathVariable Long userId) {
        return commentService.patchComment(userId, commentId, updateCommentRequest);
    }

    @DeleteMapping("comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long userId, @PathVariable Long commentId) {
        commentService.deleteComment(userId, commentId);
    }

    @GetMapping("/comments")
    public List<CommentDto> getCommentsByUserId(@PathVariable Long userId, @RequestParam(defaultValue = "0") Integer from,
                                                @RequestParam(defaultValue = "10") Integer size) {
        return commentService.getCommentsByUser(userId, from, size);
    }
}
