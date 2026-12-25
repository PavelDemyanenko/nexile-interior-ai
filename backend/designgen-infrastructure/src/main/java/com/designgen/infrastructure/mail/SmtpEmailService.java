package com.designgen.infrastructure.mail;

import java.util.Objects;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import lombok.extern.slf4j.Slf4j;

/**
 * Plain SMTP transport for local development - point it at a catch-all inbox like Mailpit
 * (docker run -p 1025:1025 -p 8025:8025 axllent/mailpit) to see real emails without touching
 * the production Postbox/SES integration. Same templates/copy as {@link PostboxEmailService},
 * via the shared {@link EmailTemplateRenderer}.
 */
@Slf4j
public class SmtpEmailService extends RenderingEmailService {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public SmtpEmailService(JavaMailSender mailSender, String fromAddress, EmailTemplateRenderer renderer) {
        super(renderer);
        this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
        this.fromAddress = Objects.requireNonNull(fromAddress, "fromAddress");
    }

    @Override
    protected void send(String to, EmailTemplateRenderer.RenderedEmail email) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(email.subject());
            helper.setText(email.text(), email.html());
            mailSender.send(message);
            log.info("Email sent via SMTP: to={}, subject={}", to, email.subject());
        } catch (MessagingException e) {
            log.error("Failed to send email via SMTP: to={}, subject={}, error={}", to, email.subject(), e.getMessage());
            throw new RuntimeException("Failed to send email to " + to, e);
        }
    }
}
