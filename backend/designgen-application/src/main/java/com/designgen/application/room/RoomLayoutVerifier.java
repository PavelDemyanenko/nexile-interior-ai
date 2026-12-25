package com.designgen.application.room;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import com.designgen.infrastructure.storage.StorageService;

import lombok.extern.slf4j.Slf4j;

/**
 * Compares the room in a generated picture with the room in the uploaded photo (both analysed by
 * {@link RoomAnalyzer}, several votes each) and reports whether the window and the big pieces stayed where they were.
 * A metric only: the result is logged and recorded in the response metadata, nothing is regenerated or blocked.
 */
@Slf4j
@Component
@ConditionalOnExpression("'${llm.provider:}' == 'openrouter' and ${room-analysis.enabled:true} and ${room-analysis.verify.enabled:true}")
public class RoomLayoutVerifier {

    /** big pieces that must survive a redesign in the same place (the sofa is checked on its own) */
    private static final Set<String> BIG_PIECES = Set.of("storage", "bed", "tv_unit", "table");

    public record Check(boolean pass, List<String> problems) {
        /** short primitive text for the response metadata (the client reads metadata values as primitives) */
        public String summary() {
            return pass ? "PASS" : "FAIL: " + String.join("; ", problems);
        }
    }

    private final RoomAnalyzer analyzer;
    private final StorageService storageService;

    public RoomLayoutVerifier(RoomAnalyzer analyzer, StorageService storageService) {
        this.analyzer = analyzer;
        this.storageService = storageService;
    }

    /** @return the check, or empty when the picture could not be analysed (fail-open) */
    public Optional<Check> verify(RoomAnalysis source, String generatedImagePath) {
        try {
            byte[] bytes = storageService.download(generatedImagePath);
            return analyzer.analyze(bytes).map(result -> compare(source, result));
        } catch (Exception e) {
            log.warn("Room layout check skipped: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** window walls and the sofa's wall must be unchanged; every LARGE big piece must still be there, at least medium */
    static Check compare(RoomAnalysis source, RoomAnalysis result) {
        List<String> problems = new ArrayList<>();
        if (!source.windows().isEmpty() && !source.windowWalls().equals(result.windowWalls())) {
            problems.add("window moved from " + source.windowWalls() + " to " + result.windowWalls());
        }
        if (source.has("sofa") && !result.wallsOf("sofa").containsAll(source.wallsOf("sofa"))) {
            problems.add("sofa moved from " + source.wallsOf("sofa") + " to " + result.wallsOf("sofa"));
        }
        for (RoomAnalysis.Item item : source.existing()) {
            if (!BIG_PIECES.contains(item.category()) || RoomAnalysis.sizeRank(item.frameShare()) < 2) {
                continue;
            }
            boolean kept = result.existing().stream().anyMatch(r -> r.category().equals(item.category())
                    && r.wall().equals(item.wall()) && RoomAnalysis.sizeRank(r.frameShare()) >= 1);
            if (!kept) {
                problems.add("large " + item.category() + " on the " + item.wall() + " wall is gone");
            }
        }
        return new Check(problems.isEmpty(), List.copyOf(problems));
    }
}
