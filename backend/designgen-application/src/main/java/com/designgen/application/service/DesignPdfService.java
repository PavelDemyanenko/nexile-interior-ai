package com.designgen.application.service;

import org.springframework.stereotype.Service;

import com.designgen.infrastructure.mail.DesignCompletedEmailData;
import com.designgen.infrastructure.mail.EmailTemplateRenderer;
import com.designgen.infrastructure.pdf.DesignPdfRenderer;
import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Generates the printable PDF version of the combined design-completed email, on demand from
 * {@link NotificationManager}. A completed task is immutable (products/description are set once
 * and never revised), so the PDF is stored at a deterministic per-task key and reused on every
 * subsequent send (original completion, or a "Список на почту" resend) instead of regenerating.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DesignPdfService {

  private final DesignPdfRenderer pdfRenderer;
  private final EmailTemplateRenderer emailTemplateRenderer;
  private final StorageService storageService;

  /**
   * Returns the storage key of a PDF for this task, generating and uploading it first if it
   * doesn't exist yet. Returns {@code null} (never throws) if rendering fails - the combined
   * email is still sent, just without a "Скачать PDF" button.
   */
  public String ensurePdf(String taskId, DesignCompletedEmailData data) {
    String path = "design-pdf/" + taskId + ".pdf";
    if (storageService.exists(path)) {
      return path;
    }
    try {
      byte[] pdf = pdfRenderer.render(emailTemplateRenderer.designCompleted(data, false).html());
      storageService.upload(path, pdf, "application/pdf");
      return path;
    } catch (Exception e) {
      log.warn("Failed to generate PDF for task {}", taskId, e);
      return null;
    }
  }
}
