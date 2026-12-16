package org.rutebanken.tiamat.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.Duration;

@Converter
public class XmlDurationAttributeConverter implements AttributeConverter<Duration, String> {

    private static final DatatypeFactory DATATYPE_FACTORY;

    static {
        try {
            DATATYPE_FACTORY = DatatypeFactory.newInstance();
        } catch (DatatypeConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String convertToDatabaseColumn(Duration duration) {
        return duration == null ? null : duration.toString();
    }

    @Override
    public Duration convertToEntityAttribute(String value) {
        return value == null || value.isBlank() ? null : DATATYPE_FACTORY.newDuration(value);
    }
}
