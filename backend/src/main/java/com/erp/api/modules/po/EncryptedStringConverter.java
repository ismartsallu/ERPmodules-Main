package com.erp.api.modules.po;

import com.erp.api.shared.FieldProtector;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {
    @Override
    public String convertToDatabaseColumn(String attribute) {
        return FieldProtector.protect(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return FieldProtector.unprotect(dbData);
    }
}
