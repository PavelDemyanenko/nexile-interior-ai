package com.designgen.application.ai;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback {@link AiGateway} implementation used when no provider-specific
 * adapter is active (i.e. {@code llm.provider} is not {@code google-genai}).
 *
 * <p>Returns a programmatically generated 1024×768 placeholder image and a
 * JSON description that includes {@code style} and {@code items} fields, so
 * the full ReAct loop works end-to-end without any external API call.
 *
 * <p>Adds a configurable delay (default 60s) to simulate real generation time
 * for testing status/progress screens.
 */
public class MockAiGateway implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(MockAiGateway.class);

    private final long generationDelayMs;

    public MockAiGateway(long generationDelayMs) {
        this.generationDelayMs = generationDelayMs;
    }

    private static final String MOCK_DESCRIPTION =
            "{\"description\":\"Скандинавская гостиная с естественным светом. "
                    + "Лёгкие текстильные акценты, деревянная мебель тёплых оттенков, "
                    + "минималистичный декор.\","
                    + "\"style\":\"Скандинавский\","
                    + "\"mood\":\"Уютный и светлый\","
                    + "\"roomType\":\"Гостиная\","
                    + "\"colorPalette\":[\"#FFFFFF — Белый\",\"#F5F2EC — Бежевый\","
                    + "\"#8B7355 — Тёплый древесный\",\"#C4C7C8 — Светло-серый\"],"
                    + "\"keyElements\":[\"Деревянный паркет\",\"Белые стены\","
                    + "\"Льняные шторы\",\"Кашпо с растением\"],"
                    + "\"items\":[\"диван\",\"кресло\",\"столик\",\"торшер\",\"ковёр\","
                    + "\"подушки\",\"шторы\",\"кашпо\",\"полка\",\"люстра\"]}";

    @Override
    public GenerationResult generateDesign(GenerationRequest request) {
        log.info("MockAiGateway.generateDesign: prompt length={}, model={}, delay={}ms",
                request.prompt() != null ? request.prompt().length() : 0,
                request.model(), generationDelayMs);

        if (generationDelayMs > 0) {
            try {
                Thread.sleep(generationDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        return new GenerationResult(generatePlaceholderImage(), MOCK_DESCRIPTION);
    }

    @Override
    public BatchJobResult submitBatch(BatchRequest request) {
        log.warn("MockAiGateway.submitBatch: not supported ({} items)", request.items().size());
        throw new UnsupportedOperationException("Batch submission not supported in mock mode");
    }

    @Override
    public BatchJobCheckResult checkBatchJob(String jobName) {
        log.warn("MockAiGateway.checkBatchJob: not supported ({})", jobName);
        return new BatchJobCheckResult(BatchStatus.RUNNING, null,
                "Batch polling not supported in mock mode");
    }

    private static byte[] generatePlaceholderImage() {
        try {
            int width = 1024;
            int height = 768;
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();

            g.setPaint(new GradientPaint(0, 0, new Color(245, 242, 236),
                    width, height, new Color(200, 190, 175)));
            g.fillRect(0, 0, width, height);

            g.setColor(new Color(139, 115, 85));
            g.fillRect(0, 600, width, 168);

            g.setColor(new Color(120, 100, 70));
            g.fillRect(80, 380, 320, 220);

            g.setColor(new Color(230, 225, 215));
            g.fillRect(110, 410, 260, 120);

            g.setColor(new Color(180, 165, 140));
            g.fillRect(450, 450, 160, 150);

            g.setColor(new Color(90, 80, 65));
            g.fillRect(500, 490, 60, 40);

            g.setColor(new Color(70, 90, 60));
            g.fillOval(700, 380, 80, 120);

            g.setColor(new Color(255, 250, 240));
            g.fillRect(200, 100, 624, 250);

            g.setColor(new Color(180, 175, 165));
            g.drawRect(200, 100, 624, 250);

            g.setColor(new Color(210, 200, 180, 80));
            g.fillRect(250, 130, 520, 190);

            g.dispose();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", baos);
            return baos.toByteArray();
        } catch (Exception e) {
            log.warn("Failed to generate placeholder image, using fallback", e);
            return Base64.getDecoder().decode(
                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");
        }
    }
}
