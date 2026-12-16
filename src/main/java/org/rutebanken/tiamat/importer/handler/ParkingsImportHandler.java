/*
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved by
 * the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *   https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */

package org.rutebanken.tiamat.importer.handler;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.cp.lock.FencedLock;
import jakarta.xml.bind.JAXBElement;
import org.apache.commons.lang3.StringUtils;
import org.rutebanken.netex.model.*;
import org.rutebanken.tiamat.importer.ImportParams;
import org.rutebanken.tiamat.importer.ImportType;
import org.rutebanken.tiamat.importer.filter.ZoneTopographicPlaceFilter;
import org.rutebanken.tiamat.importer.initial.ParallelInitialParkingImporter;
import org.rutebanken.tiamat.importer.merging.TransactionalMergingParkingsImporter;
import org.rutebanken.tiamat.model.Parking;
import org.rutebanken.tiamat.model.ParkingResponsibilityRole;
import org.rutebanken.tiamat.netex.NetexUtils;
import org.rutebanken.tiamat.netex.mapping.NetexMapper;
import org.rutebanken.tiamat.netex.mapping.PublicationDeliveryHelper;
import org.rutebanken.tiamat.netex.mapping.mapper.ParkingMapper;
import org.rutebanken.tiamat.validator.FieldLengthValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ParkingsImportHandler {

    private static final Logger logger = LoggerFactory.getLogger(ParkingsImportHandler.class);
    /**
     * Hazelcast lock key for merging stop place import.
     */
    private static final String PARKING_IMPORT_LOCK_KEY = "STOP_PLACE_MERGING_IMPORT_LOCK_KEY";
    @Autowired
    private PublicationDeliveryHelper publicationDeliveryHelper;

    @Autowired
    private NetexMapper netexMapper;

    @Autowired
    private ZoneTopographicPlaceFilter zoneTopographicPlaceFilter;

    @Autowired
    private TransactionalMergingParkingsImporter transactionalMergingParkingsImporter;

    @Autowired
    private ParallelInitialParkingImporter parallelInitialParkingImporter;

    @Autowired
    private HazelcastInstance hazelcastInstance;

    private final FieldLengthValidator fieldLengthValidator;

    public ParkingsImportHandler(FieldLengthValidator fieldLengthValidator) {
        this.fieldLengthValidator = fieldLengthValidator;
    }

    public void handleParkings(SiteFrame netexSiteFrame, ImportParams importParams, AtomicInteger parkingsCreatedOrUpdated, SiteFrame responseSiteframe) {
        if (!publicationDeliveryHelper.hasParkings(netexSiteFrame)) {
            logger.info("No parkings found, skip.");
            return;
        }
        List<Parking> tiamatParking = netexMapper.mapParkingsToTiamatModel(netexSiteFrame.getParkings().getParking());

        int numberOfParkingsBeforeFiltering = tiamatParking.size();
        logger.info("About to filter {} parkings based on topographic references: {}", tiamatParking.size(), importParams.targetTopographicPlaces);
        tiamatParking = zoneTopographicPlaceFilter.filterByTopographicPlaceMatch(importParams.targetTopographicPlaces, tiamatParking);
        logger.info("Got {} parkings (was {}) after filtering by: {}", tiamatParking.size(), numberOfParkingsBeforeFiltering, importParams.targetTopographicPlaces);

        if (importParams.onlyMatchOutsideTopographicPlaces != null && !importParams.onlyMatchOutsideTopographicPlaces.isEmpty()) {
            numberOfParkingsBeforeFiltering = tiamatParking.size();
            logger.info("Filtering parkings outside given list of topographic places: {}", importParams.onlyMatchOutsideTopographicPlaces);
            tiamatParking = zoneTopographicPlaceFilter.filterByTopographicPlaceMatch(importParams.onlyMatchOutsideTopographicPlaces, tiamatParking, true);
            logger.info("Got {} parkings (was {}) after filtering", tiamatParking.size(), numberOfParkingsBeforeFiltering);
        }


        Collection<org.rutebanken.netex.model.Parking> importedParkings;

        if (importParams.importType == null || importParams.importType.equals(ImportType.MERGE)) {
            final FencedLock lock = hazelcastInstance.getCPSubsystem().getLock(PARKING_IMPORT_LOCK_KEY);
            lock.lock();
            try {
                importedParkings = transactionalMergingParkingsImporter.importParkings(tiamatParking, parkingsCreatedOrUpdated);
            } finally {
                lock.unlock();
            }
        } else if (importParams.importType.equals(ImportType.INITIAL)) {
            importedParkings = parallelInitialParkingImporter.importParkings(tiamatParking, parkingsCreatedOrUpdated);
        } else {
            logger.warn("Import type " + importParams.importType + " not implemented. Will not match parking.");
            importedParkings = new ArrayList<>(0);
        }

        if (!importedParkings.isEmpty()) {
            responseSiteframe.withParkings(
                    new ParkingsInFrame_RelStructure()
                            .withParking(importedParkings));
        }

        logger.info("Mapped {} parkings!!", tiamatParking.size());
    }

    public void handleParkingsGeneralFrame(List<org.rutebanken.netex.model.Parking> tiamatParking, ImportParams importParams, List<JAXBElement<? extends EntityStructure>> members, AtomicInteger parkingsCreatedOrUpdated, ParkingFrameMembers frameMembers) {
        List<Parking> parkingsParsed = parseParkings(tiamatParking, frameMembers);
        // every text value must fit in its database column, otherwise the whole file is rejected before any parking is saved
        fieldLengthValidator.checkAll(parkingsParsed);

        int numberOfParkingsBeforeFiltering = parkingsParsed.size();
        logger.info("About to filter {} parkings based on topographic references: {}", parkingsParsed.size(), importParams.targetTopographicPlaces);
        parkingsParsed = zoneTopographicPlaceFilter.filterByTopographicPlaceMatch(importParams.targetTopographicPlaces, parkingsParsed);
        logger.info("Got {} parkings (was {}) after filtering by: {}", parkingsParsed.size(), numberOfParkingsBeforeFiltering, importParams.targetTopographicPlaces);

        if (importParams.onlyMatchOutsideTopographicPlaces != null && !importParams.onlyMatchOutsideTopographicPlaces.isEmpty()) {
            numberOfParkingsBeforeFiltering = parkingsParsed.size();
            logger.info("Filtering parkings outside given list of topographic places: {}", importParams.onlyMatchOutsideTopographicPlaces);
            parkingsParsed = zoneTopographicPlaceFilter.filterByTopographicPlaceMatch(importParams.onlyMatchOutsideTopographicPlaces, parkingsParsed, true);
            logger.info("Got {} parkings (was {}) after filtering", parkingsParsed.size(), numberOfParkingsBeforeFiltering);
        }

        Collection<org.rutebanken.netex.model.Parking> importedParkings;
        if (importParams.importType == null || importParams.importType.equals(ImportType.MERGE)) {
            final FencedLock lock = hazelcastInstance.getCPSubsystem().getLock(PARKING_IMPORT_LOCK_KEY);
            lock.lock();
            try {
                importedParkings = transactionalMergingParkingsImporter.importParkings(parkingsParsed, parkingsCreatedOrUpdated);
            } catch (Exception e) {
                logger.error("Error during import : ", e);
                throw new RuntimeException(e);
            } finally {
                lock.unlock();
            }
        } else if (importParams.importType.equals(ImportType.INITIAL)) {
            importedParkings = parallelInitialParkingImporter.importParkings(parkingsParsed, parkingsCreatedOrUpdated);
        } else {
            logger.warn("Import type " + importParams.importType + " not implemented. Will not match parking.");
            importedParkings = new ArrayList<>(0);
        }

        if (!importedParkings.isEmpty()) {
            NetexUtils.getMembers(org.rutebanken.netex.model.Parking.class, members);
        }

        logger.info("Mapped {} parkings !!", tiamatParking.size());
    }

    private List<Parking> parseParkings(List<org.rutebanken.netex.model.Parking> netexParkingsInFrame, ParkingFrameMembers frameMembers) {
        if (netexParkingsInFrame.isEmpty())
            return null;

        Map<String, ResponsibilitySet> responsibilitySetMap = frameMembers.responsibilitySetsById();
        Map<String, Organisation_VersionStructure> organisationMap = frameMembers.organisationsById();
        Map<String, TransportType> transportTypeMap = frameMembers.transportTypesById();
        Map<String, TypeOfPaymentMethod> topmMap = frameMembers.typesOfPaymentMethodById();
        Map<String, TypeOfParking> typeOfParkingMap = frameMembers.typesOfParkingById();
        Map<String, DayType> dayTypeMap = frameMembers.dayTypesById();
        Map<String, OperatingDay> operatingDayMap = frameMembers.operatingDaysById();
        Map<String, ValidityTrigger> validityTriggerMap = frameMembers.validityTriggersById();

        List<Parking> parkingsList = new ArrayList<>();

        new ArrayList<>(netexParkingsInFrame).forEach(netexParking -> {
            Parking parkingTiamat = netexMapper.mapToTiamatModel(netexParking);

            mapResponsibilities(netexParking, parkingTiamat, responsibilitySetMap, organisationMap, frameMembers.typesOfResponsibilityRoleById());

            if (netexParking.getTypeOfParkingRef() != null) {
                TypeOfParking typeOfParking = typeOfParkingMap.get(netexParking.getTypeOfParkingRef().getRef());
                if (typeOfParking != null && typeOfParking.getName() != null) {
                    parkingTiamat.setTypeOfParkingName(typeOfParking.getName().getValue());
                }
            }
            if (!dayTypeMap.isEmpty() || !operatingDayMap.isEmpty()) {
                parkingTiamat.setAvailabilityConditions(ParkingMapper.mapAvailabilityConditions(netexParking, dayTypeMap, operatingDayMap));
            }
            if (!validityTriggerMap.isEmpty()) {
                parkingTiamat.setValidityTriggers(ParkingMapper.mapValidityTriggers(netexParking, validityTriggerMap));
            }
            if (netexParking.getTypesOfPaymentMethod() != null) {
                netexMapper.parseToSetTypeOfPaymentMethods(netexParking, parkingTiamat, topmMap);
            }
            if (netexParking.getVehicleTypes() != null) {
                netexMapper.parseToSetTransportTypes(netexParking, parkingTiamat, transportTypeMap);
            }
            if (netexParking.getParkingProperties() != null) {
                netexMapper.parseToSetParkingProperties(netexParking, parkingTiamat);
            }
            if (netexParking.getParkingAreas() != null) {
                netexMapper.parseToSetParkingAreas(netexParking, parkingTiamat);
            }
            if (netexParking.getPlaceEquipments() != null) {
                netexMapper.parseToSetPlaceEquipments(netexParking, parkingTiamat);
            }
            parkingsList.add(parkingTiamat);
        });
        return parkingsList;
    }

    static void mapResponsibilities(org.rutebanken.netex.model.Parking netexParking, Parking parkingTiamat,
                                    Map<String, ResponsibilitySet> responsibilitySetMap,
                                    Map<String, Organisation_VersionStructure> organisationMap,
                                    Map<String, TypeOfResponsibilityRole> typeOfResponsibilityRoleMap) {
        Organisation_VersionStructure owner = null;
        Organisation_VersionStructure operator = null;

        List<ParkingResponsibilityRole> responsibilityRoles = new ArrayList<>();
        String operatorRefId = netexParking.getOrganisationRef() != null && netexParking.getOrganisationRef().getValue() != null ?
                netexParking.getOrganisationRef().getValue().getRef() : null;

        ResponsibilitySet responsibilitySet = netexParking.getResponsibilitySetRef() == null ?
                null : responsibilitySetMap.get(netexParking.getResponsibilitySetRef());
        if (responsibilitySet != null && responsibilitySet.getRoles() != null) {
            for (ResponsibilityRoleAssignment_VersionedChildStructure role : responsibilitySet.getRoles().getResponsibilityRoleAssignment()) {
                responsibilityRoles.add(toResponsibilityRole(role, organisationMap, typeOfResponsibilityRoleMap));
                if (role.getResponsibleOrganisationRef() == null) {
                    continue;
                }
                Organisation_VersionStructure organisation = organisationMap.get(role.getResponsibleOrganisationRef().getRef());
                if (organisation == null) {
                    continue;
                }
                if (owner == null && role.getStakeholderRoleType().contains(StakeholderRoleTypeEnumeration.ENTITY_LEGAL_OWNERSHIP)) {
                    owner = organisation;
                }
                if (operator == null && role.getStakeholderRoleType().contains(StakeholderRoleTypeEnumeration.OPERATION)) {
                    operator = organisation;
                }
            }
        }

        if (operatorRefId != null) {
            Organisation_VersionStructure organisation = organisationMap.get(operatorRefId);
            if (organisation != null) {
                operator = organisation;
            }
            ParkingResponsibilityRole operatorRole = responsibilityRoles.stream()
                    .filter(role -> operatorRefId.equals(role.getOrganisationImportedId()))
                    .findFirst()
                    .orElseGet(() -> {
                        ParkingResponsibilityRole organisationOnly = new ParkingResponsibilityRole();
                        organisationOnly.setResponsibilitySetRole(false);
                        fillOrganisation(organisationOnly, operatorRefId, netexParking.getOrganisationRef().getValue().getVersionRef(), organisationMap);
                        responsibilityRoles.add(organisationOnly);
                        return organisationOnly;
                    });
            operatorRole.setOperatorRef(true);
        }
        parkingTiamat.setResponsibilityRoles(responsibilityRoles);

        if (owner != null) {
            parkingTiamat.setSiret(StringUtils.trimToNull(owner.getCompanyNumber()));
            parkingTiamat.setOwnerName(organisationName(owner));
            parkingTiamat.setOwnerOrganisationType(organisationType(owner));
        }
        if (operator != null) {
            parkingTiamat.setOperator(organisationName(operator));
            parkingTiamat.setOperatorSiret(StringUtils.trimToNull(operator.getCompanyNumber()));
            parkingTiamat.setOperatorOrganisationType(organisationType(operator));
        }
    }

    private static ParkingResponsibilityRole toResponsibilityRole(ResponsibilityRoleAssignment_VersionedChildStructure role,
                                                                  Map<String, Organisation_VersionStructure> organisationMap,
                                                                  Map<String, TypeOfResponsibilityRole> typeOfResponsibilityRoleMap) {
        ParkingResponsibilityRole responsibilityRole = new ParkingResponsibilityRole();
        responsibilityRole.setResponsibilitySetRole(true);
        responsibilityRole.setStakeholderRoleTypes(joinValues(role.getStakeholderRoleType().stream().map(StakeholderRoleTypeEnumeration::value).toList()));
        responsibilityRole.setDataRoleTypes(joinValues(role.getDataRoleType().stream().map(DataRoleTypeEnumeration::value).toList()));
        if (role.getTypeOfResponsibilityRoleRef() != null && StringUtils.isNotBlank(role.getTypeOfResponsibilityRoleRef().getRef())) {
            String typeOfResponsibilityRoleId = role.getTypeOfResponsibilityRoleRef().getRef();
            responsibilityRole.setTypeOfResponsibilityRoleRef(typeOfResponsibilityRoleId);
            TypeOfResponsibilityRole typeOfResponsibilityRole = typeOfResponsibilityRoleMap.get(typeOfResponsibilityRoleId);
            if (typeOfResponsibilityRole != null) {
                responsibilityRole.setTypeOfResponsibilityRoleExternal(false);
                responsibilityRole.setTypeOfResponsibilityRoleName(multilingualValue(typeOfResponsibilityRole.getName()));
                responsibilityRole.setTypeOfResponsibilityRoleShortName(multilingualValue(typeOfResponsibilityRole.getShortName()));
                responsibilityRole.setTypeOfResponsibilityRoleDescription(multilingualValue(typeOfResponsibilityRole.getDescription()));
                responsibilityRole.setTypeOfResponsibilityRolePrivateCode(typeOfResponsibilityRole.getPrivateCode() != null ?
                        typeOfResponsibilityRole.getPrivateCode().getValue() : null);
            } else {
                responsibilityRole.setTypeOfResponsibilityRoleExternal(StringUtils.isNotBlank(role.getTypeOfResponsibilityRoleRef().getVersionRef()));
            }
        }
        if (role.getDescription() != null) {
            responsibilityRole.setRoleDescription(StringUtils.trimToNull(role.getDescription().getValue()));
        }
        if (role.getResponsibleOrganisationRef() != null) {
            fillOrganisation(responsibilityRole, role.getResponsibleOrganisationRef().getRef(),
                    role.getResponsibleOrganisationRef().getVersionRef(), organisationMap);
        }
        return responsibilityRole;
    }

    private static void fillOrganisation(ParkingResponsibilityRole responsibilityRole, String organisationId, String versionRef,
                                         Map<String, Organisation_VersionStructure> organisationMap) {
        responsibilityRole.setOrganisationImportedId(organisationId);
        Organisation_VersionStructure organisation = organisationMap.get(organisationId);
        if (organisation == null) {
            responsibilityRole.setOrganisationExternal(StringUtils.isNotBlank(versionRef));
            return;
        }
        responsibilityRole.setOrganisationExternal(false);
        responsibilityRole.setOrganisationNetexClass(organisation.getClass().getSimpleName());
        responsibilityRole.setCompanyNumber(StringUtils.trimToNull(organisation.getCompanyNumber()));
        responsibilityRole.setOrganisationName(organisationName(organisation));
        responsibilityRole.setOrganisationShortName(multilingualValue(organisation.getShortName()));
        responsibilityRole.setOrganisationLegalName(multilingualValue(organisation.getLegalName()));
        responsibilityRole.setOrganisationTypes(joinValues(organisation.getOrganisationType().stream().map(OrganisationTypeEnumeration::value).toList()));
        ContactStructure contact = organisation.getContactDetails();
        if (contact != null) {
            responsibilityRole.setContactPerson(multilingualValue(contact.getContactPerson()));
            responsibilityRole.setEmail(StringUtils.trimToNull(contact.getEmail()));
            responsibilityRole.setPhone(StringUtils.trimToNull(contact.getPhone()));
            responsibilityRole.setFax(StringUtils.trimToNull(contact.getFax()));
            responsibilityRole.setUrl(StringUtils.trimToNull(contact.getUrl()));
            responsibilityRole.setFurtherDetails(multilingualValue(contact.getFurtherDetails()));
        }
    }

    private static String multilingualValue(MultilingualString multilingualString) {
        return multilingualString == null ? null : StringUtils.trimToNull(multilingualString.getValue());
    }

    private static String joinValues(List<String> values) {
        return values.isEmpty() ? null : String.join(" ", values);
    }

    private static String organisationName(Organisation_VersionStructure organisation) {
        return organisation.getName() == null ? null : StringUtils.trimToNull(organisation.getName().getValue());
    }

    private static String organisationType(Organisation_VersionStructure organisation) {
        return organisation.getOrganisationType().stream()
                .findFirst()
                .map(OrganisationTypeEnumeration::value)
                .orElse(null);
    }
}
