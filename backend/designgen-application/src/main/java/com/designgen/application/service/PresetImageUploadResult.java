package com.designgen.application.service;

import java.util.List;

/** Result of {@link PresetImageService#uploadImages} - the preset's image fields after the update. */
public record PresetImageUploadResult(String slug, String imageUrl, List<String> galleryImages) {
}
