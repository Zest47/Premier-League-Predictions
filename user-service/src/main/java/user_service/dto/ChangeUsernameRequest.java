package user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangeUsernameRequest(

        @NotBlank
        @Size(min = 3, max = 30)
        @Pattern(regexp = "[A-Za-z0-9_-]+")
        String newUsername,

        @NotBlank
        @Size(max = 72)
        String currentPassword

) {}
