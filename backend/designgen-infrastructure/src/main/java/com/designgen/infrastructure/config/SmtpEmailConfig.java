package com.designgen.infrastructure.config;

import java.util.Properties;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.designgen.infrastructure.mail.EmailService;
import com.designgen.infrastructure.mail.EmailTemplateRenderer;
import com.designgen.infrastructure.mail.SmtpEmailService;

import lombok.extern.slf4j.Slf4j;

/**
 * SMTP email transport. Locally it points at a catch-all inbox like Mailpit
 * (docker run -d -p 1025:1025 -p 8025:8025 axllent/mailpit, UI at localhost:8025); in the cloud it
 * talks to a real mailbox over implicit TLS ({@code email.smtp.ssl=true}, port 465).
 * Opt in with {@code EMAIL_ENABLED=true EMAIL_PROVIDER=smtp} - {@link PostboxEmailConfig}
 * (Yandex Postbox / SES) is the default provider whenever {@code email.provider} is unset.
 */
@Slf4j
@Configuration
@ConditionalOnExpression("${email.enabled:false} and '${email.provider:postbox}'.equals('smtp')")
public class SmtpEmailConfig {

    @Value("${email.smtp.host:localhost}")
    private String host;

    @Value("${email.smtp.port:1025}")
    private int port;

    @Value("${email.smtp.username:}")
    private String username;

    @Value("${email.smtp.password:}")
    private String password;

    @Value("${email.postbox.from-address:no-reply@designgen.local}")
    private String fromAddress;

    /** Implicit TLS (SMTPS, typically port 465) - needed for a real mail provider; off for a local Mailpit. */
    @Value("${email.smtp.ssl:false}")
    private boolean ssl;

    @Bean
    public JavaMailSender javaMailSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        boolean auth = !username.isBlank();
        if (auth) {
            sender.setUsername(username);
            sender.setPassword(password);
        }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", String.valueOf(auth));
        props.put("mail.smtp.starttls.enable", "false");
        props.put("mail.smtp.ssl.enable", String.valueOf(ssl));
        // a dead provider must not hang the request thread that triggered the mail
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        return sender;
    }

    @Bean
    public EmailService smtpEmailService(JavaMailSender javaMailSender, EmailTemplateRenderer renderer) {
        log.info("SMTP EmailService enabled: host={}, port={}, ssl={}, from={}", host, port, ssl, fromAddress);
        return new SmtpEmailService(javaMailSender, fromAddress, renderer);
    }
}
