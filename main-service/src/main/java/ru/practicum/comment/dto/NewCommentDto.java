package ru.practicum.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class NewCommentDto {

    @NotBlank(message = "Текст комментария не должен быть пустым")
    @Size(min = 3, max = 5000, message = "Текст комментария должен быть от 3 до 5000 символов")
    private String text;
}
