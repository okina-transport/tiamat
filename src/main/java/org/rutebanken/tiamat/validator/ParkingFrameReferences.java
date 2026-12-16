package org.rutebanken.tiamat.validator;

import jakarta.xml.bind.JAXBElement;
import org.rutebanken.netex.model.*;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public record ParkingFrameReferences(Set<String> responsibilitySets,
                                     Set<String> organisations,
                                     Set<String> transportTypes,
                                     Set<String> typesOfPaymentMethod,
                                     Set<String> typesOfParking,
                                     Set<String> dayTypes,
                                     Set<String> operatingDays,
                                     Set<String> validityTriggers,
                                     Set<String> typesOfResponsibilityRole) {

    public static ParkingFrameReferences of(Collection<JAXBElement<? extends EntityStructure>> members) {
        ParkingFrameReferences references = new ParkingFrameReferences(new HashSet<>(), new HashSet<>(), new HashSet<>(),
                new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>());
        for (JAXBElement<? extends EntityStructure> member : members) {
            Object value = member.getValue();
            String id = member.getValue().getId();
            if (value instanceof ResponsibilitySet) {
                references.responsibilitySets.add(id);
            } else if (value instanceof Organisation_VersionStructure) {
                references.organisations.add(id);
            } else if (value instanceof TransportType_VersionStructure) {
                references.transportTypes.add(id);
            } else if (value instanceof TypeOfPaymentMethod) {
                references.typesOfPaymentMethod.add(id);
            } else if (value instanceof TypeOfParking) {
                references.typesOfParking.add(id);
            } else if (value instanceof DayType) {
                references.dayTypes.add(id);
            } else if (value instanceof OperatingDay) {
                references.operatingDays.add(id);
            } else if (value instanceof ValidityTrigger) {
                references.validityTriggers.add(id);
            } else if (value instanceof TypeOfResponsibilityRole) {
                references.typesOfResponsibilityRole.add(id);
            }
        }
        return references;
    }
}
