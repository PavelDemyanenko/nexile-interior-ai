package com.designgen.domain.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "design_preset", uniqueConstraints = @UniqueConstraint(columnNames = "slug"))
public class DesignPreset {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Size(max = 100)
  @Column(nullable = false, length = 100)
  private String name;

  @NotBlank
  @Size(max = 100)
  @Column(nullable = false, unique = true, length = 100)
  private String slug;

  @Size(max = 500)
  @Column(length = 500)
  private String description;

  @NotBlank
  @Column(columnDefinition = "TEXT", nullable = false)
  private String prompt;

  @Column(columnDefinition = "TEXT")
  private String negativePrompt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "preset_remove_keywords", joinColumns = @JoinColumn(name = "preset_id"))
  @Column(name = "keyword")
  @Builder.Default
  private List<String> removeKeywords = new ArrayList<>();

  @NotBlank
  @Column(nullable = false, length = 50)
  private String style;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "preset_color_palette", joinColumns = @JoinColumn(name = "preset_id"))
  @Column(name = "color")
  @Builder.Default
  private List<String> colorPalette = new ArrayList<>();

  @Column(length = 50)
  private String mood;

  @Column(length = 50)
  private String roomType;

  @Column(length = 100)
  private String categoryGroup;

  @Size(max = 500)
  @Column(length = 500)
  private String imageUrl;

  @Column(columnDefinition = "TEXT")
  private String philosophy;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "preset_key_elements", joinColumns = @JoinColumn(name = "preset_id"))
  @Column(name = "element", length = 100)
  @Builder.Default
  private List<String> keyElements = new ArrayList<>();

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "preset_gallery_images", joinColumns = @JoinColumn(name = "preset_id"))
  @OrderColumn(name = "position")
  @Column(name = "image_url", length = 500)
  @Builder.Default
  private List<String> galleryImages = new ArrayList<>();

  @Builder.Default
  @Column(nullable = false)
  private Integer usageCount = 0;

  @Builder.Default
  @Column(nullable = false)
  private Boolean active = true;

  @Builder.Default
  @Column(nullable = false)
  private Boolean premium = false;

  @Builder.Default
  @Column(nullable = false)
  private Integer priority = 0;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;

  public List<String> getRemoveKeywords() {
    return removeKeywords != null ? new ArrayList<>(removeKeywords) : new ArrayList<>();
  }

  public void setRemoveKeywords(List<String> removeKeywords) {
    this.removeKeywords =
        removeKeywords != null ? new ArrayList<>(removeKeywords) : new ArrayList<>();
  }

  public List<String> getColorPalette() {
    return colorPalette != null ? new ArrayList<>(colorPalette) : new ArrayList<>();
  }

  public void setColorPalette(List<String> colorPalette) {
    this.colorPalette = colorPalette != null ? new ArrayList<>(colorPalette) : new ArrayList<>();
  }

  public List<String> getKeyElements() {
    return keyElements != null ? new ArrayList<>(keyElements) : new ArrayList<>();
  }

  public void setKeyElements(List<String> keyElements) {
    this.keyElements = keyElements != null ? new ArrayList<>(keyElements) : new ArrayList<>();
  }

  public List<String> getGalleryImages() {
    return galleryImages != null ? new ArrayList<>(galleryImages) : new ArrayList<>();
  }

  public void setGalleryImages(List<String> galleryImages) {
    this.galleryImages = galleryImages != null ? new ArrayList<>(galleryImages) : new ArrayList<>();
  }

  public void deactivate() {
    this.active = false;
  }
}
