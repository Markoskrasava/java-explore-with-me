package ru.practicum.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.MainServiceApplication;
import ru.practicum.exception.ConflictException;
import ru.practicum.exception.NotFoundException;
import ru.practicum.user.dto.NewUserRequest;
import ru.practicum.user.dto.UserDto;
import ru.practicum.user.service.UserService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = MainServiceApplication.class)
@ActiveProfiles("test")
@Transactional
class UserServiceImplTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    private NewUserRequest buildNewUserRequest(String name, String email) {
        NewUserRequest request = new NewUserRequest();
        request.setName(name);
        request.setEmail(email);
        return request;
    }

    @Test
    void saveUser_shouldSaveAndReturnDto() {
        NewUserRequest request = buildNewUserRequest("Иван", "ivan@test.com");

        UserDto created = userService.saveUser(request);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("Иван");
        assertThat(created.getEmail()).isEqualTo("ivan@test.com");
        assertThat(userRepository.existsById(created.getId())).isTrue();
    }

    @Test
    void saveUser_withDuplicateEmail_shouldThrowConflictException() {
        userService.saveUser(buildNewUserRequest("Иван", "dup@test.com"));

        NewUserRequest duplicate = buildNewUserRequest("Пётр", "dup@test.com");

        assertThatThrownBy(() -> userService.saveUser(duplicate))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getUsers_withoutFilters_shouldReturnAll() {
        userService.saveUser(buildNewUserRequest("A", "a@test.com"));
        userService.saveUser(buildNewUserRequest("B", "b@test.com"));
        userService.saveUser(buildNewUserRequest("C", "c@test.com"));

        List<UserDto> result = userService.getUsers(null, 0, 10);

        assertThat(result).hasSize(3);
        assertThat(result).extracting(UserDto::getName)
                .containsExactlyInAnyOrder("A", "B", "C");
    }

    @Test
    void getUsers_withEmptyIdsList_shouldReturnAll() {
        userService.saveUser(buildNewUserRequest("A", "a@test.com"));
        userService.saveUser(buildNewUserRequest("B", "b@test.com"));

        List<UserDto> result = userService.getUsers(List.of(), 0, 10);

        assertThat(result).hasSize(2);
    }

    @Test
    void getUsers_withIdsFilter_shouldReturnFiltered() {
        UserDto first = userService.saveUser(buildNewUserRequest("A", "a@test.com"));
        UserDto second = userService.saveUser(buildNewUserRequest("B", "b@test.com"));
        userService.saveUser(buildNewUserRequest("C", "c@test.com"));

        List<UserDto> result = userService.getUsers(List.of(first.getId(), second.getId()), 0, 10);

        assertThat(result).hasSize(2);
        assertThat(result).extracting(UserDto::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
    }

    @Test
    void getUsers_withUnknownIds_shouldReturnEmptyList() {
        userService.saveUser(buildNewUserRequest("A", "a@test.com"));

        List<UserDto> result = userService.getUsers(List.of(999L), 0, 10);

        assertThat(result).isEmpty();
    }

    @Test
    void getUsers_withPagination_shouldReturnPage() {
        for (int i = 0; i < 5; i++) {
            userService.saveUser(buildNewUserRequest("User" + i, "user" + i + "@test.com"));
        }

        List<UserDto> firstPage = userService.getUsers(null, 0, 2);
        List<UserDto> secondPage = userService.getUsers(null, 2, 2);

        assertThat(firstPage).hasSize(2);
        assertThat(secondPage).hasSize(2);
        assertThat(firstPage).doesNotContainAnyElementsOf(secondPage);
    }

    @Test
    void deleteUser_shouldRemoveUser() {
        UserDto created = userService.saveUser(buildNewUserRequest("Удаляемый", "delete@test.com"));

        userService.deleteUser(created.getId());

        assertThat(userRepository.existsById(created.getId())).isFalse();
    }

    @Test
    void deleteUser_whenNotFound_shouldThrowNotFoundException() {
        assertThatThrownBy(() -> userService.deleteUser(999L))
                .isInstanceOf(NotFoundException.class);
    }
}