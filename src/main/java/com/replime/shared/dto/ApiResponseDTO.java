package com.replime.shared.dto;

import lombok.*;

@Getter
@Setter
@AllArgsConstructor
@Builder
public class ApiResponseDTO {
    private boolean success;
    private String message;
}
