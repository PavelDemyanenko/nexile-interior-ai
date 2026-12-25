package com.designgen.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendProductListRequest {

    @NotBlank
    private String taskId;

    // Optional: falls back to the current user's account email when blank, so this
    // must stay nullable — @Email only validates format when a value is present.
    @Email
    private String email;
}