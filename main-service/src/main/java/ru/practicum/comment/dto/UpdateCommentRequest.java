package ru.practicum.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateCommentRequest {

    @NotBlank(message = "Текст комментария не должен быть пустым")
    @Size(min = 3, max = 5000, message = "Текст комментария должен быть от 3 до 5000 символов")
    private String text;
}
