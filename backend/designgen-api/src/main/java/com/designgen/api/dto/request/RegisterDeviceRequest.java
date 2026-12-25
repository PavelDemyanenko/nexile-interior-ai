package com.designgen.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterDeviceRequest {

    @NotBlank
    private String token;

    @NotBlank
    @Pattern(regexp = "ANDROID|IOS", message = "platform must be ANDROID or IOS")
    private String platform;
}
