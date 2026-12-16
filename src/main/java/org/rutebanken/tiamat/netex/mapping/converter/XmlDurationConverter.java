package org.rutebanken.tiamat.netex.mapping.converter;

import ma.glasnost.orika.CustomConverter;
import ma.glasnost.orika.MappingContext;
import ma.glasnost.orika.metadata.Type;
import org.springframework.stereotype.Component;

import javax.xml.datatype.Duration;

@Component
public class XmlDurationConverter extends CustomConverter<Duration, Duration> {

    @Override
    public boolean canConvert(Type<?> sourceType, Type<?> destinationType) {
        return Duration.class.isAssignableFrom(sourceType.getRawType()) && Duration.class.isAssignableFrom(destinationType.getRawType());
    }

    @Override
    public Duration convert(Duration source, Type<? extends Duration> destinationType, MappingContext mappingContext) {
        return source;
    }
}
