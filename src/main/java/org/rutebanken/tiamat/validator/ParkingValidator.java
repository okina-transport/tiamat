package org.rutebanken.tiamat.validator;

import jakarta.xml.bind.JAXBElement;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.rutebanken.netex.model.*;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.rutebanken.tiamat.config.Messages.*;
import static org.rutebanken.tiamat.netex.id.NetexIdHelper.*;
import static org.springframework.validation.ValidationUtils.rejectIfEmpty;
import static org.springframework.validation.ValidationUtils.rejectIfEmptyOrWhitespace;


@Component
public class ParkingValidator implements Validator {

    public static final int MAXIMUM_PARKING_PROPERTIES = 1;

    @Override
    public boolean supports(@NotNull Class<?> clazz) {
        return Parking.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(@NotNull Object target, @NotNull Errors errors) {
        validate((Parking) target, null, errors);
    }

    public void validate(@NotNull Parking p, ParkingFrameReferences references, @NotNull Errors errors) {
        if (!isParkingNetexId(p.getId())) {
            errors.rejectValue("id", VALIDATION_INVALID_ID_FORMAT, new Object[]{p.getId(), PARKING_ID_RE}, null);
        }
        Object[] pIdArgs = {p.getId()};
        validateVersion(p, errors, true);
        rejectIfEmptyOrWhitespace(errors, "responsibilitySetRef", VALIDATION_RESPONSIBILITY_SET_REF_REQUIRED, pIdArgs, null);
        rejectIfEmptyOrWhitespace(errors, "name.value", VALIDATION_PARKING_NAME_REQUIRED, pIdArgs, null);
        rejectIfEmpty(errors, "centroid.location.longitude", VALIDATION_PARKING_CENTROID_REQUIRED, pIdArgs, null);
        rejectIfEmpty(errors, "centroid.location.latitude", VALIDATION_PARKING_CENTROID_REQUIRED, pIdArgs, null);
        rejectIfEmpty(errors, "parkingType", VALIDATION_PARKING_TYPE_REQUIRED, pIdArgs, null);
        if (p.getParkingType() == ParkingTypeEnumeration.OTHER) {
            // when <ParkingType> is 'other' there must be a <TypeOfParkingRef>
            rejectIfEmptyOrWhitespace(errors, "typeOfParkingRef.ref",
                    VALIDATION_TOP_REQUIRED, pIdArgs, null);
        }
        if (CollectionUtils.isEmpty(p.getParkingVehicleTypes())) {
            errors.rejectValue("parkingVehicleTypes", VALIDATION_PARKING_VEHICLE_TYPES_REQUIRED, pIdArgs, null);
        } else if (p.getParkingVehicleTypes().contains(ParkingVehicleEnumeration.OTHER)) {
            if (p.getVehicleTypes() == null || CollectionUtils.isEmpty(p.getVehicleTypes().getTransportTypeRef())) {
                errors.rejectValue("vehicleTypes", VALIDATION_VEHICLE_TYPES_REQUIRED, pIdArgs, null);
            }
        }
        rejectIfEmpty(errors, "parkingLayout", VALIDATION_PARKING_LAYOUT_REQUIRED, pIdArgs, null);
        if (p.getParkingLayout() == ParkingLayoutEnumeration.OTHER) {
            rejectIfEmptyOrWhitespace(errors, "description.value", VALIDATION_DESCRIPTION_REQUIRED_FOR_LAYOUT_OTHER, pIdArgs, null);
        }
        rejectIfEmpty(errors, "totalCapacity", VALIDATION_PARKING_TOTAL_CAPACITY_REQUIRED, pIdArgs, null);
        if (CollectionUtils.isEmpty(p.getParkingPaymentProcess())) {
            errors.rejectValue("parkingPaymentProcess", VALIDATION_PARKING_PAYMENT_PROCESS_REQUIRED, pIdArgs, null);
        }
        if (CollectionUtils.isEmpty(p.getPaymentMethods())) {
            errors.rejectValue("paymentMethods", VALIDATION_PAYMENT_METHODS_REQUIRED, pIdArgs, null);
        }
        rejectIfEmptyOrWhitespace(errors, "postalAddress.postalRegion", VALIDATION_POSTAL_ADDRESS_POSTAL_REGION_REQUIRED, pIdArgs, null);
        if (p.getPostalAddress() != null && StringUtils.isNotBlank(p.getPostalAddress().getPostalRegion())
                && !p.getPostalAddress().getPostalRegion().matches(INSEE_CODE_RE)) {
            errors.rejectValue("postalAddress.postalRegion", VALIDATION_POSTAL_REGION_INVALID,
                    new Object[]{p.getId(), p.getPostalAddress().getPostalRegion()}, null);
        }
        validateAccessibilityAssessment(p, errors);
        if (p.getValidBetween().stream().anyMatch(validBetween -> validBetween.getFromDate() == null)) {
            errors.rejectValue("validBetween", VALIDATION_VALID_BETWEEN_FROM_DATE_REQUIRED, pIdArgs, null);
        }
        validateAvailabilityConditions(p, references, errors);
        validateParkingProperties(p, errors);
        validateParkingAreas(p, errors);
        validatePlaceEquipments(p, errors);
        validateVehicleEntrances(p, errors);
        validateEntrances(p, errors);
        if (references != null) {
            validateReferences(p, references, errors);
        }
    }

    private void validateVersion(@NotNull EntityInVersionStructure entity, @NotNull Errors errors, boolean required) {
        if (StringUtils.isBlank(entity.getVersion())) {
            if (required) {
                errors.rejectValue("version", VALIDATION_VERSION_REQUIRED, new Object[]{entity.getId()}, null);
            }
        } else if (!"any".equals(entity.getVersion()) && !StringUtils.isNumeric(entity.getVersion())) {
            errors.rejectValue("version", VALIDATION_VERSION_INVALID, new Object[]{entity.getId(), entity.getVersion()}, null);
        }
    }

    private void validatePlaceEquipments(@NotNull Parking p, @NotNull Errors errors) {
        if (p.getPlaceEquipments() == null) {
            return;
        }
        List<JAXBElement<?>> equipments = p.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment();
        for (int i = 0; i < equipments.size(); i++) {
            if (equipments.get(i).getValue() instanceof InstalledEquipment_VersionStructure equipment) {
                errors.pushNestedPath("placeEquipments.installedEquipmentRefOrInstalledEquipment[" + i + "].value");
                validateVersion(equipment, errors, false);
                errors.popNestedPath();
            }
            if (equipments.get(i).getValue() instanceof RefuellingEquipment refuellingEquipment && refuellingEquipment.getFuelType() == null) {
                errors.rejectValue("placeEquipments.installedEquipmentRefOrInstalledEquipment[" + i + "].value.fuelType",
                        VALIDATION_FUEL_TYPE_REQUIRED, new Object[]{refuellingEquipment.getId()}, null);
            }
        }
    }

    private void validateAccessibilityAssessment(@NotNull SiteElement_VersionStructure siteElement, @NotNull Errors errors) {
        AccessibilityAssessment accessibilityAssessment = siteElement.getAccessibilityAssessment();
        if (accessibilityAssessment == null) {
            return;
        }
        errors.pushNestedPath("accessibilityAssessment");
        validateVersion(accessibilityAssessment, errors, false);
        errors.popNestedPath();
        Object[] args = {siteElement.getId()};
        rejectIfEmpty(errors, "accessibilityAssessment.mobilityImpairedAccess", VALIDATION_MOBILITY_IMPAIRED_ACCESS_REQUIRED, args, null);
        if (accessibilityAssessment.getLimitations() != null && accessibilityAssessment.getLimitations().getAccessibilityLimitation() != null) {
            rejectIfEmpty(errors, "accessibilityAssessment.limitations.accessibilityLimitation.wheelchairAccess", VALIDATION_WHEELCHAIR_ACCESS_REQUIRED, args, null);
        }
    }

    private void validateAvailabilityConditions(@NotNull Parking p, ParkingFrameReferences references, @NotNull Errors errors) {
        List<Object> validityConditions = p.getValidityConditions() == null ?
                List.of() : p.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_();
        if (validityConditions.stream().noneMatch(vc -> vc instanceof JAXBElement<?> jaxb && jaxb.getValue() instanceof AvailabilityCondition)) {
            errors.rejectValue("validityConditions", VALIDATION_AVAILABILITY_CONDITION_REQUIRED, new Object[]{p.getId()}, null);
            return;
        }
        Set<String> linkableConditionIds = new HashSet<>();
        validityConditions.stream()
                .map(condition -> condition instanceof JAXBElement<?> jaxb ? jaxb.getValue() : condition)
                .filter(condition -> condition instanceof AvailabilityCondition || condition instanceof ValidityTrigger)
                .map(condition -> ((EntityStructure) condition).getId())
                .forEach(linkableConditionIds::add);
        if (references != null) {
            linkableConditionIds.addAll(references.validityTriggers());
        }
        errors.pushNestedPath("validityConditions");
        for (int i = 0; i < validityConditions.size(); i++) {
            if (validityConditions.get(i) instanceof ValidBetween validBetween) {
                if (validBetween.getFromDate() == null) {
                    errors.rejectValue(String.format("validityConditionRefOrValidBetweenOrValidityCondition_[%d]", i),
                            VALIDATION_VALID_BETWEEN_FROM_DATE_REQUIRED, new Object[]{p.getId()}, null);
                }
                continue;
            }
            if (!(validityConditions.get(i) instanceof JAXBElement<?> jaxb)) {
                continue;
            }
            errors.pushNestedPath(String.format("validityConditionRefOrValidBetweenOrValidityCondition_[%d].value", i));
            if (jaxb.getValue() instanceof AvailabilityCondition availabilityCondition) {
                if (availabilityCondition.isIsAvailable() == null) {
                    errors.rejectValue("", VALIDATION_IS_AVAILABLE_REQUIRED, new Object[]{p.getId()}, null);
                }
                validateTimebands(p, availabilityCondition.getTimebands(), errors);
                validateOperatingDays(p, availabilityCondition, references, errors);
                if (references != null) {
                    rejectUnknownReference(availabilityCondition.getWithConditionRef(), linkableConditionIds, p.getId(), errors);
                }
                if (availabilityCondition.getDayTypes() != null) {
                    var dayTypes = availabilityCondition.getDayTypes().getDayTypeRefOrDayType_();
                    for (int j = 0; j < dayTypes.size(); j++) {
                        JAXBElement<?> dayType = dayTypes.get(j);
                        if (dayType.getValue() instanceof DayType inlineDayType) {
                            errors.pushNestedPath(String.format("dayTypes.dayTypeRefOrDayType_[%d].value", j));
                            validateDayType(p, inlineDayType, errors);
                            errors.popNestedPath();
                        } else if (dayType.getValue() instanceof DayTypeRefStructure dayTypeRef && references != null) {
                            rejectUnknownReference(dayTypeRef, references.dayTypes(), p.getId(), errors);
                        }
                    }
                }
            } else if (jaxb.getValue() instanceof ValidityTrigger validityTrigger) {
                if (references != null) {
                    rejectUnknownReference(validityTrigger.getWithConditionRef(), linkableConditionIds, p.getId(), errors);
                }
            } else if (jaxb.getValue() instanceof VersionOfObjectRefStructure ref
                    && (references == null || !references.validityTriggers().contains(ref.getRef()))) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{ref.getRef()}, null);
            }
            errors.popNestedPath();
        }
        errors.popNestedPath();
    }

    private void validateOperatingDays(@NotNull Parking p, @NotNull AvailabilityCondition availabilityCondition,
                                       ParkingFrameReferences references, @NotNull Errors errors) {
        if (availabilityCondition.getOperatingDays() == null || availabilityCondition.getOperatingDays().getOperatingDayRefOrOperatingDay().isEmpty()) {
            return;
        }
        if (availabilityCondition.getDayTypes() != null && !availabilityCondition.getDayTypes().getDayTypeRefOrDayType_().isEmpty()) {
            errors.rejectValue("", VALIDATION_DAY_TYPES_AND_OPERATING_DAYS_EXCLUSIVE, new Object[]{p.getId()}, null);
        }
        for (Object operatingDayOrRef : availabilityCondition.getOperatingDays().getOperatingDayRefOrOperatingDay()) {
            Object value = operatingDayOrRef instanceof JAXBElement<?> jaxb ? jaxb.getValue() : operatingDayOrRef;
            if (value instanceof OperatingDay operatingDay) {
                if (operatingDay.getCalendarDate() == null || operatingDay.getEarliestTime() == null || operatingDay.getDayLength() == null) {
                    errors.rejectValue("", VALIDATION_OPERATING_DAY_FIELDS_REQUIRED, new Object[]{p.getId()}, null);
                }
            } else if (value instanceof OperatingDayRefStructure ref && references != null) {
                rejectUnknownReference(ref, references.operatingDays(), p.getId(), errors);
            }
        }
    }

    private void validateDayType(@NotNull Parking p, @NotNull DayType dayType, @NotNull Errors errors) {
        boolean hasTimebands = dayType.getTimebands() != null && !dayType.getTimebands().getTimebandRefOrTimeband().isEmpty();
        if ((dayType.getEarliestTime() == null) != (dayType.getDayLength() == null)) {
            errors.rejectValue("", VALIDATION_EARLIEST_TIME_AND_DAY_LENGTH_REQUIRED, new Object[]{p.getId()}, null);
        } else if (dayType.getEarliestTime() != null && hasTimebands) {
            errors.rejectValue("", VALIDATION_DAY_LENGTH_AND_TIMEBANDS_EXCLUSIVE, new Object[]{p.getId()}, null);
        }
        validateTimebands(p, dayType.getTimebands(), errors);
    }

    private void validateTimebands(@NotNull Parking p, Timebands_RelStructure timebands, @NotNull Errors errors) {
        if (timebands == null) {
            return;
        }
        for (Object timeband : timebands.getTimebandRefOrTimeband()) {
            if (timeband instanceof Timeband_VersionedChildStructure inlineTimeband) {
                if (inlineTimeband.getStartTime() == null || inlineTimeband.getEndTime() == null) {
                    errors.rejectValue("", VALIDATION_TIMEBAND_TIMES_REQUIRED, new Object[]{p.getId()}, null);
                }
            } else if (timeband instanceof VersionOfObjectRefStructure ref) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{ref.getRef()}, null);
            }
        }
    }

    private void validateReferences(@NotNull Parking p, @NotNull ParkingFrameReferences references, @NotNull Errors errors) {
        if (StringUtils.isNotBlank(p.getResponsibilitySetRef()) && !references.responsibilitySets().contains(p.getResponsibilitySetRef())) {
            errors.rejectValue("responsibilitySetRef", VALIDATION_UNKNOWN_REFERENCE, new Object[]{p.getId(), p.getResponsibilitySetRef()}, null);
        }
        if (p.getOrganisationRef() != null && p.getOrganisationRef().getValue() != null) {
            rejectUnknownReference(p.getOrganisationRef().getValue(), references.organisations(), p.getId(), errors);
        }
        if (p.getTypeOfParkingRef() != null) {
            rejectUnknownReference(p.getTypeOfParkingRef(), references.typesOfParking(), p.getId(), errors);
        }
        if (p.getTypesOfPaymentMethod() != null) {
            p.getTypesOfPaymentMethod().getTypeOfPaymentMethodRef()
                    .forEach(ref -> rejectUnknownReference(ref, references.typesOfPaymentMethod(), p.getId(), errors));
        }
        if (p.getVehicleTypes() != null) {
            p.getVehicleTypes().getTransportTypeRef()
                    .forEach(ref -> rejectUnknownReference(ref.getValue(), references.transportTypes(), p.getId(), errors));
        }
    }

    private void rejectUnknownReference(VersionOfObjectRefStructure ref, Set<String> knownIds, String entityId, @NotNull Errors errors) {
        if (ref == null || StringUtils.isBlank(ref.getRef()) || StringUtils.isNotBlank(ref.getVersionRef())) {
            return;
        }
        if (!knownIds.contains(ref.getRef())) {
            errors.reject(VALIDATION_UNKNOWN_REFERENCE, new Object[]{entityId, ref.getRef()}, null);
        }
    }

    private void validateParkingAreas(@NotNull Parking p, @NotNull Errors errors) {
        if (p.getParkingAreas() == null || CollectionUtils.isEmpty(p.getParkingAreas().getParkingAreaRefOrParkingArea_())) {
            return;
        }
        errors.pushNestedPath("parkingAreas");
        for (int i = 0; i < p.getParkingAreas().getParkingAreaRefOrParkingArea_().size(); i++) {
            var parkingAreaOrRef = p.getParkingAreas().getParkingAreaRefOrParkingArea_().get(i);
            errors.pushNestedPath(String.format("parkingAreaRefOrParkingArea_[%d].value", i));
            if (parkingAreaOrRef.getValue() instanceof ParkingAreaRefStructure parkingAreaRef) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{parkingAreaRef.getRef()}, null);
            } else if (parkingAreaOrRef.getValue() instanceof ParkingArea_VersionStructure parkingArea) {
                validateParkingArea(parkingArea, errors);
            }
            errors.popNestedPath(); // parkingAreaRefOrParkingArea_[i].value
        }
        errors.popNestedPath(); // parkingAreas
    }

    private void validateParkingArea(@NotNull ParkingArea_VersionStructure parkingArea, @NotNull Errors errors) {
        if (parkingArea.getId() == null || !PARKING_AREA_ID_PATTERN.matcher(parkingArea.getId()).matches()) {
            errors.rejectValue("id", VALIDATION_INVALID_ID_FORMAT, new Object[]{parkingArea.getId(), PARKING_AREA_ID_RE}, null);
        }
        validateParkingComponent(parkingArea, errors);
        if (CollectionUtils.isEmpty(parkingArea.getRest())) {
            return;
        }
        for (int j = 0; j < parkingArea.getRest().size(); j++) {
            var rest = parkingArea.getRest().get(j);
            errors.pushNestedPath(String.format("rest[%d].value", j));
            if (rest.getValue() instanceof ParkingBayRefStructure ref) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{ref.getRef()}, null);
            } else if (rest.getValue() instanceof ParkingBay parkingBay) {
                validateParkingComponent(parkingBay, errors);
            } else if (rest.getValue() instanceof ParkingBays_RelStructure bays) {
                for (int k = 0; k < bays.getParkingBayRefOrParkingBay_().size(); k++) {
                    if (bays.getParkingBayRefOrParkingBay_().get(k).getValue() instanceof ParkingBay parkingBay) {
                        errors.pushNestedPath(String.format("parkingBayRefOrParkingBay_[%d].value", k));
                        validateParkingComponent(parkingBay, errors);
                        errors.popNestedPath();
                    }
                }
            } else if (rest.getValue() instanceof ParkingProperties_RelStructure parkingPropertiesRelStructure) {
                for (int k = 0; k < parkingPropertiesRelStructure.getParkingProperties().size(); k++) {
                    errors.pushNestedPath(String.format("parkingProperties[%d]", k));
                    validateParkingProperties(parkingPropertiesRelStructure.getParkingProperties().get(k), errors);
                    errors.popNestedPath();
                }
            } else if (rest.getValue() instanceof ParkingProperties parkingProperties) {
                validateParkingProperties(parkingProperties, errors);
            }
            errors.popNestedPath(); // rest[j].value
        }
    }

    private void validateSiteComponent(@NotNull SiteComponent_VersionStructure siteComponent, @NotNull Errors errors) {
        rejectIfEmptyOrWhitespace(errors, "siteRef.ref", VALIDATION_SITE_REF_REQUIRED, new Object[]{siteComponent.getId()});
    }

    private void validateParkingComponent(@NotNull ParkingComponent_VersionStructure parkingComponent, @NotNull Errors errors) {
        if (!(parkingComponent instanceof ParkingBay)) {
            rejectIfEmpty(errors, "maximumHeight", VALIDATION_MAXIMUM_HEIGHT_REQUIRED, new Object[]{parkingComponent.getId()});
        }
        validateVersion(parkingComponent, errors, false);
        validateAccessibilityAssessment(parkingComponent, errors);
        validateSiteComponent(parkingComponent, errors);
    }

    private void validateParkingProperties(@NotNull Parking p, @NotNull Errors errors) {
        if (p.getParkingProperties() == null || CollectionUtils.isEmpty(p.getParkingProperties().getParkingProperties())) {
            return;
        }
        if (p.getParkingProperties().getParkingProperties().size() > MAXIMUM_PARKING_PROPERTIES) {
            errors.rejectValue("parkingProperties", VALIDATION_MAXIMUM_PARKING_PROPERTIES_EXCEEDED, new Object[]{p.getId(), MAXIMUM_PARKING_PROPERTIES, p.getParkingProperties().getParkingProperties().size()}, null);
        }
        errors.pushNestedPath("parkingProperties");
        for (int i = 0; i < p.getParkingProperties().getParkingProperties().size(); i++) {
            var parkingProperties = p.getParkingProperties().getParkingProperties().get(i);
            errors.pushNestedPath(String.format("parkingProperties[%d]", i));
            validateParkingProperties(parkingProperties, errors);
            errors.popNestedPath();
        }
        errors.popNestedPath();
    }

    private void validateParkingProperties(@NotNull ParkingProperties_VersionedChildStructure parkingProperties, @NotNull Errors errors) {
        if (CollectionUtils.isEmpty(parkingProperties.getParkingVehicleTypes())) {
            errors.rejectValue("parkingVehicleTypes", VALIDATION_PARKING_VEHICLE_TYPES_REQUIRED, new Object[]{parkingProperties.getId()}, null);
        } else if (parkingProperties.getParkingVehicleTypes().contains(ParkingVehicleEnumeration.OTHER)) {
            rejectIfEmptyOrWhitespace(errors, "vehicleTypes", VALIDATION_VEHICLE_TYPES_REQUIRED, new Object[]{parkingProperties.getId()});
        }
        if (parkingProperties.getSpaces() == null || CollectionUtils.isEmpty(parkingProperties.getSpaces().getParkingCapacityRefOrParkingCapacity())) {
            errors.rejectValue("spaces", VALIDATION_SPACES_REQUIRED, new Object[]{parkingProperties.getId()}, null);
            return;
        }
        errors.pushNestedPath("spaces");
        var parkingCapacities = parkingProperties.getSpaces().getParkingCapacityRefOrParkingCapacity();
        for (int i = 0; i < parkingCapacities.size(); i++) {
            errors.pushNestedPath(String.format("parkingCapacityRefOrParkingCapacity[%d]", i));
            if (parkingCapacities.get(i) instanceof ParkingCapacityRefStructure ref) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS,
                        new Object[]{ref.getRef()}, null);
            } else if (parkingCapacities.get(i) instanceof ParkingCapacity parkingCapacity) {
                validateParkingCapacity(parkingCapacity, errors);
            }
            errors.popNestedPath();
        }
        errors.popNestedPath();
    }

    private void validateVehicleEntrances(Parking p, Errors errors) {
        if (p.getVehicleEntrances() == null || CollectionUtils.isEmpty(p.getVehicleEntrances().getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles())) {
            return;
        }
        errors.pushNestedPath("vehicleEntrances");
        var parkingEntrances = p.getVehicleEntrances().getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles();
        for (int i = 0; i < parkingEntrances.size(); i++) {
            errors.pushNestedPath(String.format("parkingEntranceForVehiclesRefOrParkingEntranceForVehicles[%d]", i));
            if (parkingEntrances.get(i) instanceof ParkingEntranceForVehiclesRefStructure ref) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{ref.getRef()}, null);
            } else if (parkingEntrances.get(i) instanceof ParkingEntranceForVehicles parkingEntranceForVehicles) {
                validateParkingEntranceForVehicles(parkingEntranceForVehicles, errors);
            }
            errors.popNestedPath();
        }
        errors.popNestedPath();
    }

    private void validateEntrances(@NotNull Parking p, @NotNull Errors errors) {
        if (p.getEntrances() == null || CollectionUtils.isEmpty(p.getEntrances().getEntranceRefOrEntrance())) {
            return;
        }
        errors.pushNestedPath("entrances");
        var entrances = p.getEntrances().getEntranceRefOrEntrance();
        for (int i = 0; i < entrances.size(); i++) {
            errors.pushNestedPath(String.format("entranceRefOrEntrance[%d].value", i));
            if (entrances.get(i).getValue() instanceof ParkingPassengerEntranceRefStructure ref) {
                errors.rejectValue("", VALIDATION_MUST_NOT_CONTAIN_REFS, new Object[]{ref.getRef()}, null);
            } else if (entrances.get(i).getValue() instanceof ParkingPassengerEntrance_VersionStructure ppe) {
                validateParkingPassengerEntrance(ppe, errors);
            }
            errors.popNestedPath();
        }
        errors.popNestedPath();
    }

    private void validateParkingCapacity(@NotNull ParkingCapacity_VersionedChildStructure parkingCapacity, @NotNull Errors errors) {
        validateVersion(parkingCapacity, errors, false);
        if (parkingCapacity.getParkingVehicleType() == ParkingVehicleEnumeration.OTHER) {
            if (parkingCapacity.getTransportTypeRef() == null || parkingCapacity.getTransportTypeRef().getValue() ==
                    null || StringUtils.isBlank(parkingCapacity.getTransportTypeRef().getValue().getRef()))
                errors.rejectValue("transportTypeRef", VALIDATION_TRANSPORT_TYPE_REF_REQUIRED,
                        new Object[]{parkingCapacity.getId()}, null);
        }
    }

    private void validateParkingEntranceForVehicles(@NotNull ParkingEntranceForVehicles__VersionStructure parkingEntranceForVehicle, @NotNull Errors errors) {
        rejectIfEmpty(errors, "centroid.location.longitude", VALIDATION_PARKING_CENTROID_REQUIRED, new Object[]{parkingEntranceForVehicle.getId()}, null);
        rejectIfEmpty(errors, "centroid.location.latitude", VALIDATION_PARKING_CENTROID_REQUIRED, new Object[]{parkingEntranceForVehicle.getId()}, null);
        validateVersion(parkingEntranceForVehicle, errors, false);
        validateAccessibilityAssessment(parkingEntranceForVehicle, errors);
        validateSiteComponent(parkingEntranceForVehicle, errors);
    }

    private void validateParkingPassengerEntrance(@NotNull ParkingPassengerEntrance_VersionStructure parkingPassengerEntrance, @NotNull Errors errors) {
        rejectIfEmpty(errors, "centroid.location.longitude", VALIDATION_PARKING_CENTROID_REQUIRED, new Object[]{parkingPassengerEntrance.getId()}, null);
        rejectIfEmpty(errors, "centroid.location.latitude", VALIDATION_PARKING_CENTROID_REQUIRED, new Object[]{parkingPassengerEntrance.getId()}, null);
        validateVersion(parkingPassengerEntrance, errors, false);
        validateAccessibilityAssessment(parkingPassengerEntrance, errors);
        validateSiteComponent(parkingPassengerEntrance, errors);
    }

}
