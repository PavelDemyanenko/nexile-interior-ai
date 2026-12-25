package com.designgen.infrastructure.pdf;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

/**
 * Pure-Java HTML+CSS-to-PDF renderer (no headless browser needed - the email templates have no
 * JS-dependent layout). {@code openhtmltopdf} requires well-formed XML input, but the existing
 * email HTML isn't authored as strict XHTML, so jsoup parses it tolerantly first and converts to
 * a W3C DOM ({@link W3CDom}) before handing it off.
 *
 * <p>The renderer's built-in PDF base fonts (Helvetica/Times/etc.) have no Cyrillic glyphs, and
 * the templates' CSS {@code font-family} references (Geist, JetBrains Mono) are Google-Fonts
 * names this server-side renderer never fetches - so any Cyrillic text would render as missing
 * glyphs. DejaVu Sans (bundled under {@code fonts/}, Bitstream Vera-licensed, redistributable)
 * has full Cyrillic coverage and is registered as an explicit fallback the templates' CSS lists
 * after those unresolvable names, so it's what actually gets used. It's bundled as a classpath
 * resource rather than relying on the OS since the deployment target
 * ({@code amazoncorretto-alpine}) ships with zero fonts installed.
 */
@Component
public class OpenHtmlToPdfRenderer implements DesignPdfRenderer {

    private static final String FONT_FAMILY = "DejaVu Sans";

    @Override
    public byte[] render(String html) {
        Document jsoupDoc = Jsoup.parse(html);
        jsoupDoc.outputSettings().syntax(Document.OutputSettings.Syntax.xml);
        org.w3c.dom.Document w3cDoc = new W3CDom().fromJsoup(jsoupDoc);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFont(() -> fontStream("/fonts/DejaVuSans.ttf"), FONT_FAMILY, 400, FontStyle.NORMAL, true);
            builder.useFont(() -> fontStream("/fonts/DejaVuSans-Bold.ttf"), FONT_FAMILY, 700, FontStyle.NORMAL, true);
            builder.withW3cDocument(w3cDoc, "");
            builder.toStream(baos);
            builder.run();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render PDF", e);
        }
    }

    private InputStream fontStream(String classpathResource) {
        InputStream stream = getClass().getResourceAsStream(classpathResource);
        if (stream == null) {
            throw new IllegalStateException("Missing bundled font resource: " + classpathResource);
        }
        return stream;
    }
}
