package com.designgen.application.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.DesignGeneration;
import com.designgen.domain.repository.DesignGenerationRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class GalleryService {

    private final DesignGenerationRepository designGenerationRepository;
    private final PresetService presetService;

    @Transactional
    public DesignGeneration saveGeneration(DesignState state, int creditsSpent) {
        String generationId = UUID.randomUUID().toString();
        String imagePath = state.getFinalImagePath() != null
                ? state.getFinalImagePath()
                : state.getGeneratedImagePath();

        if (imagePath == null || imagePath.isBlank()) {
            log.warn("Saving generation with no image path for task {}", state.getTaskId());
            imagePath = "unknown";
        }

        DesignGeneration generation = DesignGeneration.builder()
                .generationId(generationId)
                .userId(state.getUserId())
                .taskId(state.getTaskId())
                .presetSlug(state.getPresetSlug())
                .categoryGroup(resolveCategoryGroup(state.getPresetSlug(), state.getStyle()))
                .imagePath(imagePath)
                .designPrompt(state.getDesignPrompt())
                .negativePrompt(state.getNegativePrompt())
                .style(state.getStyle())
                .mood(state.getMood())
                .roomType(state.getRoomType())
                .description(state.getDescription())
                .creditsSpent(creditsSpent)
                .build();

        DesignGeneration saved = designGenerationRepository.save(generation);
        log.info("Saved generation {} for user {}", generationId, state.getUserId());
        return saved;
    }

    /**
     * {@code style} is a shared free-text label that can appear under several
     * different {@code categoryGroup}s, so it's only used as a fallback when no
     * {@code presetSlug} was recorded (e.g. a custom-prompt generation), and even
     * then only when the style is unambiguous - see {@link PresetService#resolveCategoryGroupByStyle}.
     */
    private String resolveCategoryGroup(String presetSlug, String style) {
        if (presetSlug != null && !presetSlug.isBlank()) {
            return presetService.getCategoryGroupBySlug(presetSlug).orElse(null);
        }
        if (style != null) {
            return presetService.resolveCategoryGroupByStyle(style).orElse(null);
        }
        return null;
    }

    @Transactional(readOnly = true)
    public Page<DesignGeneration> getUserGallery(String userId, Pageable pageable) {
        return designGenerationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<DesignGeneration> getUserGalleryFiltered(String userId, String style,
                                                          LocalDateTime dateFrom, Pageable pageable) {
        if (style != null && dateFrom != null) {
            return designGenerationRepository
                    .findByUserIdAndStyleAndCreatedAtAfterOrderByCreatedAtDesc(userId, style, dateFrom, pageable);
        } else if (style != null) {
            return designGenerationRepository
                    .findByUserIdAndStyleOrderByCreatedAtDesc(userId, style, pageable);
        } else if (dateFrom != null) {
            return designGenerationRepository
                    .findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, dateFrom, pageable);
        } else {
            return designGenerationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
    }

    @Transactional(readOnly = true)
    public DesignGeneration getGeneration(String generationId) {
        return designGenerationRepository.findByGenerationId(generationId)
                .orElseThrow(() -> new RuntimeException("Generation not found: " + generationId));
    }

    @Transactional(readOnly = true)
    public List<DesignGeneration> getRecentGenerations(String userId, int days) {
        return designGenerationRepository.findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(
                userId, LocalDateTime.now().minusDays(days));
    }

    @Transactional(readOnly = true)
    public long countGenerationsThisMonth(String userId) {
        LocalDateTime monthStart = LocalDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0);
        return designGenerationRepository.countByUserIdAndCreatedAtAfter(userId, monthStart);
    }

    @Transactional
    public void deleteGeneration(String generationId, String userId) {
        DesignGeneration gen = designGenerationRepository.findByGenerationId(generationId)
                .orElseThrow(() -> new BusinessException("Generation not found: " + generationId,
                        ErrorCodes.TASK_NOT_FOUND));

        if (!gen.getUserId().equals(userId)) {
            throw new BusinessException("Access denied", ErrorCodes.AUTHORIZATION_FAILED);
        }

        designGenerationRepository.delete(gen);
        log.info("Deleted generation {} for user {}", generationId, userId);
    }
}