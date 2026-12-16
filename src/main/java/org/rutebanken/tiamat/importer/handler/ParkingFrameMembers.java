package org.rutebanken.tiamat.importer.handler;

import org.rutebanken.netex.model.*;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public record ParkingFrameMembers(List<Organisation_VersionStructure> organisations,
                                  List<ResponsibilitySet> responsibilitySets,
                                  List<TransportType> transportTypes,
                                  List<TypeOfPaymentMethod> typesOfPaymentMethod,
                                  List<TypeOfParking> typesOfParking,
                                  List<DayType> dayTypes,
                                  List<OperatingDay> operatingDays,
                                  List<ValidityTrigger> validityTriggers,
                                  List<TypeOfResponsibilityRole> typesOfResponsibilityRole) {

    public static ParkingFrameMembers empty() {
        return new ParkingFrameMembers(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    public Map<String, Organisation_VersionStructure> organisationsById() {
        return byId(organisations, Organisation_VersionStructure::getId);
    }

    public Map<String, ResponsibilitySet> responsibilitySetsById() {
        return byId(responsibilitySets, ResponsibilitySet::getId);
    }

    public Map<String, TransportType> transportTypesById() {
        return byId(transportTypes, TransportType::getId);
    }

    public Map<String, TypeOfPaymentMethod> typesOfPaymentMethodById() {
        return byId(typesOfPaymentMethod, TypeOfPaymentMethod::getId);
    }

    public Map<String, TypeOfParking> typesOfParkingById() {
        return byId(typesOfParking, TypeOfParking::getId);
    }

    public Map<String, DayType> dayTypesById() {
        return byId(dayTypes, DayType::getId);
    }

    public Map<String, OperatingDay> operatingDaysById() {
        return byId(operatingDays, OperatingDay::getId);
    }

    public Map<String, ValidityTrigger> validityTriggersById() {
        return byId(validityTriggers, ValidityTrigger::getId);
    }

    public Map<String, TypeOfResponsibilityRole> typesOfResponsibilityRoleById() {
        return byId(typesOfResponsibilityRole, TypeOfResponsibilityRole::getId);
    }

    private static <T> Map<String, T> byId(List<T> objects, Function<T, String> id) {
        return objects.stream().collect(Collectors.toMap(id, Function.identity(), (first, second) -> first));
    }
}
