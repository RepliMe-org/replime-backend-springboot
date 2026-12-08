package com.replime.user.dto;

import com.replime.user.entity.Role;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class LoginResponseDTO {
    @NotBlank
    String token;

    @NotBlank
    String username;

    @NotBlank
    Role role;
}
