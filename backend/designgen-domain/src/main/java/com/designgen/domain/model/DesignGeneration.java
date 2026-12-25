package com.designgen.domain.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "design_generation", schema = "designgen")
public class DesignGeneration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "generation_id", nullable = false, unique = true, length = 36)
    private String generationId;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "task_id", length = 36)
    private String taskId;

    @Column(name = "preset_slug", length = 100)
    private String presetSlug;

    @Column(name = "category_group", length = 50)
    private String categoryGroup;

    @Column(name = "image_path", nullable = false, length = 500)
    private String imagePath;

    @Column(name = "thumbnail_path", length = 500)
    private String thumbnailPath;

    @Column(name = "design_prompt", columnDefinition = "TEXT")
    private String designPrompt;

    @Column(name = "negative_prompt", columnDefinition = "TEXT")
    private String negativePrompt;

    @Column(name = "style", length = 50)
    private String style;

    @Column(name = "mood", length = 50)
    private String mood;

    @Column(name = "room_type", length = 50)
    private String roomType;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "credits_spent", nullable = false)
    private Integer creditsSpent;

    @Column(name = "quality_score")
    private Double qualityScore;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}