package com.designgen.api.dto.request;

import jakarta.validation.constraints.NotBlank;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Admin-triggered "Новости и акции" send to one account. Only {@code userId} is required -
 * the rest fall back to a sample offer in the controller, so this doubles as an easy way to
 * preview what the template looks like without composing real campaign copy first.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendMarketingEmailRequest {

    @NotBlank
    private String userId;

    private String badge;
    private String subject;
    private String headline;
    private String bodyHtml;
}
