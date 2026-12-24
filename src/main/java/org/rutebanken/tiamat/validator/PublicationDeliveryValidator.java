package org.rutebanken.tiamat.validator;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.rutebanken.netex.model.*;
import org.rutebanken.tiamat.general.ImportErrorLimit;
import org.rutebanken.tiamat.netex.NetexConstants;
import org.rutebanken.tiamat.netex.NetexUtils;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import java.util.*;
import java.util.regex.Pattern;

import static org.rutebanken.tiamat.config.Messages.*;
import static org.springframework.validation.ValidationUtils.rejectIfEmptyOrWhitespace;

@Component
public class PublicationDeliveryValidator implements Validator {

    public static final int MAXIMUM_PARKING_DEPTH = 3;

    private static final Pattern SIRET_PATTERN = Pattern.compile("^\\d{14}$");

    private final ParkingValidator parkingValidator;
    private final PointOfInterestValidator pointOfInterestValidator;

    public PublicationDeliveryValidator(ParkingValidator parkingValidator, PointOfInterestValidator pointOfInterestValidator) {
        this.parkingValidator = parkingValidator;
        this.pointOfInterestValidator = pointOfInterestValidator;
    }

    @Override
    public boolean supports(@NotNull Class<?> clazz) {
        return PublicationDeliveryStructure.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(@NotNull Object target, @NotNull Errors errors) {
        var publicationDelivery = (PublicationDeliveryStructure) target;
        ParkingFrameReferences references = ParkingFrameReferences.of(NetexUtils.getGeneralFrameMembers(publicationDelivery));
        errors.pushNestedPath("dataObjects");
        for (int i = 0; i < publicationDelivery.getDataObjects().getCompositeFrameOrCommonFrame().size(); i++) {
            var frame = publicationDelivery.getDataObjects().getCompositeFrameOrCommonFrame().get(i);
            errors.pushNestedPath(String.format("compositeFrameOrCommonFrame[%d].value", i));
            if (frame.getValue() instanceof CompositeFrame compositeFrame) {
                validateCompositeFrame(compositeFrame, references, errors);
            } else {
                validateFrame(frame.getValue(), references, errors);
            }
            errors.popNestedPath();
            if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                break;
            }
        }
        errors.popNestedPath();
    }

    private void validateCompositeFrame(@NotNull CompositeFrame compositeFrame, @NotNull ParkingFrameReferences references, @NotNull Errors errors) {
        if (compositeFrame.getFrames() == null) {
            return;
        }
        errors.pushNestedPath("frames");
        for (int i = 0; i < compositeFrame.getFrames().getCommonFrame().size(); i++) {
            errors.pushNestedPath(String.format("commonFrame[%d].value", i));
            validateFrame(compositeFrame.getFrames().getCommonFrame().get(i).getValue(), references, errors);
            errors.popNestedPath();
            if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                break;
            }
        }
        errors.popNestedPath();
    }

    private void validateFrame(Common_VersionFrameStructure frame, @NotNull ParkingFrameReferences references, @NotNull Errors errors) {
        if (frame instanceof GeneralFrame generalFrame) {
            validateGeneralFrame(generalFrame, references, errors);
        } else if (frame instanceof SiteFrame siteFrame) {
            validatePointsOfInterest(siteFrame, errors);
            validateSiteFrameParkings(siteFrame, errors);
        }
    }

    private void validateGeneralFrame(@NotNull GeneralFrame generalFrame, @NotNull ParkingFrameReferences references, @NotNull Errors errors) {
        if (generalFrame.getMembers() == null || CollectionUtils.isEmpty(generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity())) {
            return;
        }
        if (generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().stream().noneMatch(e -> e.getValue() instanceof Parking)) {
            return;
        }
        validateTypeOfFrameRef(generalFrame, errors);
        // the nested paths must be popped before leaving the frame: otherwise the paths of the following frames
        // (ex: the site frame of points of interest) are wrong and the validation fails with NotReadablePropertyException
        errors.pushNestedPath("members");
        var parkings = new ArrayList<Parking>();
        for (int j = 0; j < generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().size(); j++) {
            var entity =
                    generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().get(j);
            errors.pushNestedPath(String.format("generalFrameMemberOrDataManagedObjectOrEntity_Entity[%d]" +
                    ".value", j));
            if (entity.getValue() instanceof Parking parking) {
                parkings.add(parking);
                parkingValidator.validate(parking, references, errors);
            } else if (entity.getValue() instanceof Organisation_VersionStructure organisation) {
                validateOrganisation(organisation, errors);
            } else if (entity.getValue() instanceof ResponsibilitySet responsibilitySet) {
                validateResponsibilitySet(responsibilitySet, references, errors);
            } else if (entity.getValue() instanceof SiteComponent_VersionStructure siteComponent) {
                rejectIfEmptyOrWhitespace(errors, "siteRef.ref", VALIDATION_SITE_REF_REQUIRED,
                        new Object[]{siteComponent.getSiteRef()});
            } else if (entity.getValue() instanceof TypeOfFrame tof) {
                validateTypeOfFrame(tof, generalFrame.getId(), errors);
            }
            errors.popNestedPath();
            if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                // too many errors: the other entities are not checked
                break;
            }
        }
        validateParkingDepth(parkings, errors);
        errors.popNestedPath(); // members
    }

    private void validateSiteFrameParkings(@NotNull SiteFrame siteFrame, @NotNull Errors errors) {
        if (siteFrame.getParkings() == null || CollectionUtils.isEmpty(siteFrame.getParkings().getParking())) {
            return;
        }
        errors.pushNestedPath("parkings");
        var parkings = siteFrame.getParkings().getParking();
        for (int j = 0; j < parkings.size(); j++) {
            errors.pushNestedPath(String.format("parking[%d]", j));
            parkingValidator.validate(parkings.get(j), null, errors);
            errors.popNestedPath(); // parking[%d]
            if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                // too many errors: the other parkings are not checked
                break;
            }
        }
        validateParkingDepth(parkings, errors);
        errors.popNestedPath(); // parkings
    }

    private void validateParkingDepth(@NotNull List<Parking> parkings, @NotNull Errors errors) {
        Set<String> parkingTopLevelIds = new HashSet<>();
        Map<String, List<String>> parentToChildrenParking = new HashMap<>();
        for (Parking parking : parkings) {
            if (parking.getParentZoneRef() != null) {
                parentToChildrenParking.computeIfAbsent(parking.getParentZoneRef().getRef(), k -> new ArrayList<>()).add(parking.getId());
            } else {
                // parking has no ParentZoneRef, it may be top level of a multilevel parking
                parkingTopLevelIds.add(parking.getId());
            }
        }
        for (String parkingTopLevelId : parkingTopLevelIds) {
            // initial depth is 1
            int parkingDepth = getParkingDepth(parkingTopLevelId, parentToChildrenParking, 1);
            if (parkingDepth > MAXIMUM_PARKING_DEPTH) {
                errors.rejectValue("", VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED, new Object[]{parkingTopLevelId, MAXIMUM_PARKING_DEPTH, parkingDepth}, null);
                if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                    // too many errors: the other parkings are not checked
                    break;
                }
            }
        }
    }

    private void validatePointsOfInterest(@NotNull SiteFrame siteFrame, @NotNull Errors errors) {
        if (siteFrame.getPointsOfInterest() == null || CollectionUtils.isEmpty(siteFrame.getPointsOfInterest().getPointOfInterest())) {
            return;
        }
        errors.pushNestedPath("pointsOfInterest");
        var pointsOfInterest = siteFrame.getPointsOfInterest().getPointOfInterest();
        for (int i = 0; i < pointsOfInterest.size(); i++) {
            errors.pushNestedPath(String.format("pointOfInterest[%d]", i));
            pointOfInterestValidator.validate(pointsOfInterest.get(i), errors);
            errors.popNestedPath();
            if (ImportErrorLimit.isExceeded(errors.getErrorCount())) {
                // too many errors: the other points of interest are not checked
                break;
            }
        }
        errors.popNestedPath();
    }

    /**
     * Recursive function to retrieve parking depth
     *
     * @param parkingId               id of parking
     * @param parentToChildrenParking parent to children parking relationship (one parking may have 0 to N children)
     * @param depth                   depth of current parking
     * @return depth of the deepest parking below the current one
     */
    private int getParkingDepth(String parkingId, Map<String, List<String>> parentToChildrenParking, int depth) {
        if (CollectionUtils.isEmpty(parentToChildrenParking.get(parkingId))) {
            // lower level parking reached
            return depth;
        }
        int maxDepth = depth;
        for (var childParkingId : parentToChildrenParking.get(parkingId)) {
            maxDepth = Math.max(maxDepth, getParkingDepth(childParkingId, parentToChildrenParking, depth + 1));
        }
        return maxDepth;
    }

    private void validateTypeOfFrameRef(@NotNull GeneralFrame generalFrame, @NotNull Errors errors) {
        String tofRef = generalFrame.getTypeOfFrameRef() != null ? generalFrame.getTypeOfFrameRef().getRef() : null;
        if (StringUtils.isNotBlank(tofRef)) {
            if (!StringUtils.equals(NetexConstants.NETEX_PARKING_TOF_ID, StringUtils.removeEnd(tofRef, ":"))) {
                errors.rejectValue("typeOfFrameRef.ref", VALIDATION_TOF_REF_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_ID, generalFrame.getId(), tofRef}, null);
            }
            return;
        }
        if (generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().stream().noneMatch(e -> e.getValue() instanceof TypeOfFrame)) {
            errors.rejectValue("typeOfFrameRef", VALIDATION_TOF_REQUIRED, new Object[]{generalFrame.getId(), NetexConstants.NETEX_PARKING_TOF_ID}, null);
        }
    }

    private void validateTypeOfFrame(@NotNull TypeOfFrame tof, String generalFrameId, @NotNull Errors errors) {
        String name = tof.getName() != null ? tof.getName().getValue() : null;
        String description = tof.getDescription() != null ? tof.getDescription().getValue() : null;
        if (!StringUtils.equals(NetexConstants.NETEX_PARKING_TOF_ID, tof.getId())) {
            errors.rejectValue("id", VALIDATION_TOF_ID_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_ID, tof.getId(), tof.getId(), generalFrameId}, null);
        }
        if (!StringUtils.equals(NetexConstants.NETEX_PARKING_TOF_VERSION, tof.getVersion())) {
            errors.rejectValue("version", VALIDATION_TOF_VERSION_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_VERSION, tof.getId(), tof.getVersion(), generalFrameId}, null);
        }
        if (!StringUtils.equals(NetexConstants.NETEX_PARKING_TOF_NAME, name)) {
            errors.rejectValue("name.value", VALIDATION_TOF_NAME_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_NAME, tof.getId(), name, generalFrameId}, null);
        }
        if (!StringUtils.equalsAny(description,
                NetexConstants.NETEX_PARKING_TOF_DESCRIPTION, NetexConstants.NETEX_PARKING_TOF_LEGACY_DESCRIPTION)) {
            errors.rejectValue("description.value", VALIDATION_TOF_DESCRIPTION_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_DESCRIPTION, tof.getId(), description, generalFrameId}, null);
        }
    }


    private void validateOrganisation(@NotNull Organisation_VersionStructure organisation, @NotNull Errors errors) {
        Object[] args = {organisation.getId()};
        if (StringUtils.isBlank(organisation.getCompanyNumber())) {
            errors.rejectValue("companyNumber", VALIDATION_COMPANY_NUMBER_REQUIRED, args, null);
        } else if (!SIRET_PATTERN.matcher(organisation.getCompanyNumber().trim()).matches()) {
            errors.rejectValue("companyNumber", VALIDATION_COMPANY_NUMBER_INVALID, new Object[]{organisation.getId(), organisation.getCompanyNumber()}, null);
        }
        if (CollectionUtils.isEmpty(organisation.getOrganisationType())) {
            errors.rejectValue("organisationType", VALIDATION_ORGANISATION_TYPE_REQUIRED, args, null);
        }
    }

    private void validateResponsibilitySet(@NotNull ResponsibilitySet responsibilitySet, @NotNull ParkingFrameReferences references, @NotNull Errors errors) {
        if (responsibilitySet.getRoles() == null || CollectionUtils.isEmpty(responsibilitySet.getRoles().getResponsibilityRoleAssignment())) {
            errors.rejectValue("roles", VALIDATION_RESPONSIBILITY_ROLES_REQUIRED, new Object[]{responsibilitySet.getId()}, null);
            return;
        }
        for (var role : responsibilitySet.getRoles().getResponsibilityRoleAssignment()) {
            var typeOfResponsibilityRoleRef = role.getTypeOfResponsibilityRoleRef();
            if (typeOfResponsibilityRoleRef != null && StringUtils.isNotBlank(typeOfResponsibilityRoleRef.getRef())
                    && StringUtils.isBlank(typeOfResponsibilityRoleRef.getVersionRef())
                    && !references.typesOfResponsibilityRole().contains(typeOfResponsibilityRoleRef.getRef())) {
                errors.reject(VALIDATION_UNKNOWN_REFERENCE, new Object[]{responsibilitySet.getId(), typeOfResponsibilityRoleRef.getRef()}, null);
            }
            var organisationRef = role.getResponsibleOrganisationRef();
            if (organisationRef != null && StringUtils.isNotBlank(organisationRef.getRef())
                    && StringUtils.isBlank(organisationRef.getVersionRef())
                    && !references.organisations().contains(organisationRef.getRef())) {
                errors.reject(VALIDATION_UNKNOWN_REFERENCE, new Object[]{responsibilitySet.getId(), organisationRef.getRef()}, null);
            }
        }
    }
}
