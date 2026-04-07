package com.membership.common.encryption;

import com.membership.common.config.SpringContextHolder;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class AesEncryptConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return encryptionService().encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return encryptionService().decrypt(dbData);
    }

    private EncryptionService encryptionService() {
        return SpringContextHolder.getBean(EncryptionService.class);
    }
}
