package com.designgen.infrastructure.pdf;

/** Renders an HTML string (an already-rendered transactional email body) to PDF bytes. */
public interface DesignPdfRenderer {

    byte[] render(String html);
}
