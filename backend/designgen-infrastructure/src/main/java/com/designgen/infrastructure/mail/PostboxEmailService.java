package com.designgen.infrastructure.mail;

import java.util.Objects;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;

@Slf4j
public class PostboxEmailService extends RenderingEmailService {

    private final SesV2Client sesV2Client;
    private final String fromAddress;

    public PostboxEmailService(SesV2Client sesV2Client, String fromAddress, EmailTemplateRenderer renderer) {
        super(renderer);
        this.sesV2Client = Objects.requireNonNull(sesV2Client, "sesV2Client");
        this.fromAddress = Objects.requireNonNull(fromAddress, "fromAddress");
    }

    @Override
    protected void send(String to, EmailTemplateRenderer.RenderedEmail email) {
        SendEmailRequest request = SendEmailRequest.builder()
                .fromEmailAddress(fromAddress)
                .destination(Destination.builder().toAddresses(to).build())
                .content(EmailContent.builder()
                        .simple(Message.builder()
                                .subject(Content.builder().data(email.subject()).charset("UTF-8").build())
                                .body(Body.builder()
                                        .text(Content.builder().data(email.text()).charset("UTF-8").build())
                                        .html(Content.builder().data(email.html()).charset("UTF-8").build())
                                        .build())
                                .build())
                        .build())
                .build();

        try {
            SendEmailResponse response = sesV2Client.sendEmail(request);
            log.info("Email sent via Postbox: to={}, subject={}, messageId={}",
                    to, email.subject(), response.messageId());
        } catch (Exception e) {
            log.error("Failed to send email via Postbox: to={}, subject={}, error={}",
                    to, email.subject(), e.getMessage());
            throw new RuntimeException("Failed to send email to " + to, e);
        }
    }
}
