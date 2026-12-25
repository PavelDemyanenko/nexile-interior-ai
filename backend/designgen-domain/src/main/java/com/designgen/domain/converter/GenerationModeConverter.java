package com.designgen.domain.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import com.designgen.domain.model.GenerationMode;

@Converter(autoApply = false)
public class GenerationModeConverter implements AttributeConverter<GenerationMode, String> {

    @Override
    public String convertToDatabaseColumn(GenerationMode attribute) {
        return attribute != null ? attribute.getCode() : null;
    }

    @Override
    public GenerationMode convertToEntityAttribute(String dbData) {
        return GenerationMode.fromCode(dbData);
    }
}
