package ru.practicum.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.MainServiceApplication;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.GlobalExceptionHandler;
import ru.practicum.exception.NotFoundException;
import ru.practicum.user.dto.NewUserRequest;
import ru.practicum.user.dto.UserDto;
import ru.practicum.user.service.UserService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminUserController.class)
@Import(GlobalExceptionHandler.class)
@ContextConfiguration(classes = MainServiceApplication.class)
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserService userService;

    private UserDto buildUserDto(Long id, String name, String email) {
        UserDto dto = new UserDto();
        dto.setId(id);
        dto.setName(name);
        dto.setEmail(email);
        return dto;
    }

    private NewUserRequest buildNewUserRequest(String name, String email) {
        NewUserRequest request = new NewUserRequest();
        request.setName(name);
        request.setEmail(email);
        return request;
    }

    @Test
    void createUser_shouldReturn201AndDto() throws Exception {
        UserDto response = buildUserDto(1L, "Иван", "ivan@test.com");

        when(userService.saveUser(any(NewUserRequest.class))).thenReturn(response);

        mockMvc.perform(post("/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildNewUserRequest("Иван", "ivan@test.com"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.name").value("Иван"))
                .andExpect(jsonPath("$.email").value("ivan@test.com"));
    }

    @Test
    void createUser_withInvalidEmail_shouldReturn400() throws Exception {
        mockMvc.perform(post("/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildNewUserRequest("Иван", "not-an-email"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createUser_withBlankName_shouldReturn400() throws Exception {
        mockMvc.perform(post("/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildNewUserRequest("", "ivan@test.com"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createUser_withDuplicateEmail_shouldReturn409() throws Exception {
        when(userService.saveUser(any(NewUserRequest.class)))
                .thenThrow(new ConflictException("Пользователь с email=dup@test.com уже существует"));

        mockMvc.perform(post("/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildNewUserRequest("Иван", "dup@test.com"))))
                .andExpect(status().isConflict());
    }

    @Test
    void getUsers_withoutFilters_shouldReturn200AndList() throws Exception {
        UserDto first = buildUserDto(1L, "A", "a@test.com");
        UserDto second = buildUserDto(2L, "B", "b@test.com");

        when(userService.getUsers(null, 0, 10)).thenReturn(List.of(first, second));

        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[1].id").value(2L));
    }

    @Test
    void getUsers_withIds_shouldPassParamToService() throws Exception {
        UserDto response = buildUserDto(1L, "A", "a@test.com");

        when(userService.getUsers(eq(List.of(1L)), eq(0), eq(10)))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/admin/users").param("ids", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1L));
    }

    @Test
    void getUsers_withPagination_shouldPassParamsToService() throws Exception {
        when(userService.getUsers(null, 5, 3)).thenReturn(List.of());

        mockMvc.perform(get("/admin/users")
                        .param("from", "5")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getUsers_emptyResult_shouldReturnEmptyArray() throws Exception {
        when(userService.getUsers(null, 0, 10)).thenReturn(List.of());

        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void deleteUser_shouldReturn204() throws Exception {
        mockMvc.perform(delete("/admin/users/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteUser_whenNotFound_shouldReturn404() throws Exception {
        doThrow(new NotFoundException("Пользователь с id=999 не найден"))
                .when(userService).deleteUser(999L);

        mockMvc.perform(delete("/admin/users/999"))
                .andExpect(status().isNotFound());
    }
}