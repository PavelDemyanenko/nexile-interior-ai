package com.designgen.infrastructure.mail;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Content for a "Новости и акции" marketing/promo email. Unlike the transactional
 * design-completed email, sends of this are ALWAYS gated on the recipient's opt-in
 * (see {@code NotificationManager.sendMarketingEmail}) - there's no "explicit resend"
 * exception, since an opted-out account should never receive marketing content.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketingEmailData {
    /** Small eyebrow label above the headline, e.g. "СПЕЦПРЕДЛОЖЕНИЕ". Optional. */
    private String badge;
    private String subject;
    private String headline;
    /** Body content as HTML (typically one or more {@code <p>} paragraphs). */
    private String bodyHtml;
}
