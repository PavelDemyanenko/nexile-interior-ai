package com.designgen.domain.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import com.designgen.domain.model.Resolution;

@Converter(autoApply = false)
public class ResolutionConverter implements AttributeConverter<Resolution, String> {

    @Override
    public String convertToDatabaseColumn(Resolution attribute) {
        return attribute != null ? attribute.getCode() : null;
    }

    @Override
    public Resolution convertToEntityAttribute(String dbData) {
        return Resolution.fromCode(dbData);
    }
}
