package org.rutebanken.tiamat.netex.mapping.converter;

import ma.glasnost.orika.MappingContext;
import ma.glasnost.orika.converter.BidirectionalConverter;
import ma.glasnost.orika.metadata.Type;

/**
 * Version of the entities that are not mapped by DataManagedObjectStructureMapper, with the same convention: "any" is -1.
 * Not a Spring component: it must only be applied to the version fields, not to every String to Long mapping.
 */
public class VersionConverter extends BidirectionalConverter<String, Long> {

    public static final String ID = "versionConverter";

    @Override
    public Long convertTo(String version, Type<Long> destinationType, MappingContext mappingContext) {
        return "any".equals(version) ? -1L : Long.parseLong(version);
    }

    @Override
    public String convertFrom(Long version, Type<String> destinationType, MappingContext mappingContext) {
        return String.valueOf(version);
    }
}
