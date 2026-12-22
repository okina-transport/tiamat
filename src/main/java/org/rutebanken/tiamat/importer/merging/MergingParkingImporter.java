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

package org.rutebanken.tiamat.importer.merging;

import org.apache.commons.collections4.CollectionUtils;
import org.rutebanken.tiamat.importer.finder.NearbyParkingFinder;
import org.rutebanken.tiamat.importer.finder.ParkingFromOriginalIdFinder;
import org.rutebanken.tiamat.model.DataManagedObjectStructure;
import org.rutebanken.tiamat.model.InstalledEquipment_VersionStructure;
import org.rutebanken.tiamat.model.Parking;
import org.rutebanken.tiamat.model.ParkingArea;
import org.rutebanken.tiamat.model.ParkingEntrance;
import org.rutebanken.tiamat.model.ParkingProperties;
import org.rutebanken.tiamat.model.PlaceEquipment;
import org.rutebanken.tiamat.model.PostalAddress;
import org.rutebanken.tiamat.model.TransportType;
import org.rutebanken.tiamat.model.TypeOfPaymentMethod;
import org.rutebanken.tiamat.model.Value;
import org.rutebanken.tiamat.netex.mapping.NetexMapper;
import org.rutebanken.tiamat.repository.ParkingRepository;
import org.rutebanken.tiamat.repository.reference.ReferenceResolver;
import org.rutebanken.tiamat.versioning.VersionCreator;
import org.rutebanken.tiamat.versioning.save.ParkingAreasVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingEntranceVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingInstalledEquipmentsVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingPlaceEquipmentsVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingPropertiesVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingVersionedSaverService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@Qualifier("mergingParkingImporter")
@Transactional
public class MergingParkingImporter {

    private static final Logger logger = LoggerFactory.getLogger(MergingParkingImporter.class);

    private final NetexMapper netexMapper;

    private final NearbyParkingFinder nearbyParkingFinder;

    private final ParkingVersionedSaverService parkingVersionedSaverService;

    private final ParkingPropertiesVersionedSaverService parkingPropertiesVersionedSaverService;

    private final ParkingAreasVersionedSaverService parkingAreasVersionedSaverService;

    private final ParkingPlaceEquipmentsVersionedSaverService parkingPlaceEquipmentsVersionedSaverService;

    private final ParkingInstalledEquipmentsVersionedSaverService parkingInstalledEquipmentsVersionedSaverService;

    private final ParkingEntranceVersionedSaverService parkingEntranceVersionedSaverService;

    private final ParkingFromOriginalIdFinder parkingFromOriginalIdFinder;

    private final ReferenceResolver referenceResolver;

    private final VersionCreator versionCreator;

    private final MergingUtils mergingUtils;

    private final ParkingRepository parkingRepository;

    @Autowired
    public MergingParkingImporter(ParkingFromOriginalIdFinder parkingFromOriginalIdFinder,
                                  NearbyParkingFinder nearbyParkingFinder,
                                  ReferenceResolver referenceResolver,
                                  NetexMapper netexMapper,
                                  ParkingVersionedSaverService parkingVersionedSaverService,
                                  ParkingPropertiesVersionedSaverService parkingPropertiesVersionedSaverService,
                                  ParkingAreasVersionedSaverService parkingAreasVersionedSaverService,
                                  ParkingPlaceEquipmentsVersionedSaverService parkingPlaceEquipmentsVersionedSaverService,
                                  ParkingInstalledEquipmentsVersionedSaverService parkingInstalledEquipmentsVersionedSaverService, ParkingEntranceVersionedSaverService parkingEntranceVersionedSaverService,
                                  VersionCreator versionCreator,
                                  MergingUtils mergingUtils, ParkingRepository parkingRepository) {
        this.parkingFromOriginalIdFinder = parkingFromOriginalIdFinder;
        this.nearbyParkingFinder = nearbyParkingFinder;
        this.referenceResolver = referenceResolver;
        this.netexMapper = netexMapper;
        this.parkingVersionedSaverService = parkingVersionedSaverService;
        this.parkingPropertiesVersionedSaverService = parkingPropertiesVersionedSaverService;
        this.parkingAreasVersionedSaverService = parkingAreasVersionedSaverService;
        this.parkingPlaceEquipmentsVersionedSaverService = parkingPlaceEquipmentsVersionedSaverService;
        this.parkingInstalledEquipmentsVersionedSaverService = parkingInstalledEquipmentsVersionedSaverService;
        this.parkingEntranceVersionedSaverService = parkingEntranceVersionedSaverService;
        this.versionCreator = versionCreator;
        this.mergingUtils = mergingUtils;
        this.parkingRepository = parkingRepository;
    }

    /**
     * When importing site frames in multiple threads, and those site frames might contain different parkings that will be merged,
     * we run into the risk of having multiple threads trying to save the same parking.
     * <p>
     * That's why we use a striped semaphore to not work on the same parking concurrently. (SiteFrameImporter)
     * it is important to flush the session between each parking, *before* the semaphore has been released.
     * <p>
     * Attempts to use saveAndFlush or hibernate flush mode always have not been successful.
     */
    public org.rutebanken.netex.model.Parking importParking(Parking parking) {

        logger.debug("Transaction active: {}. Isolation level: {}", TransactionSynchronizationManager.isActualTransactionActive(), TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());

        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new RuntimeException("Transaction with required "
                    + "TransactionSynchronizationManager.isActualTransactionActive(): " + TransactionSynchronizationManager.isActualTransactionActive());
        }

        return netexMapper.mapToNetexModel(importParkingWithoutNetexMapping(parking));
    }

    public Parking importParkingWithoutNetexMapping(Parking newParking) {
        String idLocal = extractIdLocal(newParking);
        final Parking foundParking = findNearbyOrExistingParking(newParking);

        if (idLocal != null && !idLocal.isEmpty()) {
            String netexIdToExclude = (foundParking != null) ? foundParking.getNetexId() : null;

            if (parkingRepository.findByIdLocForOtherParking(idLocal, netexIdToExclude) > 0) {
                logger.warn("Un parking avec id_local '{}' existe déjà. Le parking {} est esquivé et ne sera ni importé, ni modifié.",
                        idLocal, newParking.getNetexId());
                return null;
            }
        }

        replaceIdsOfAreasOfOtherParkings(newParking, foundParking);

        final Parking parking;

        if (foundParking != null) {
            parking = handleAlreadyExistingParking(foundParking, newParking);
        } else {
            parking = handleCompletelyNewParking(newParking);
        }

        resolveAndFixParentSiteRef(parking);

        return parking;
    }

    /**
     * An area can have the id of an area of another parking (ex: file exported before the areas sharing an id were renumbered).
     * It gets its own id, and keeps the received one as original id: the entrances refer to it.
     */
    private void replaceIdsOfAreasOfOtherParkings(Parking incomingParking, Parking existingParking) {
        String parkingNetexId = existingParking != null ? existingParking.getNetexId() : incomingParking.getNetexId();
        for (ParkingArea area : CollectionUtils.emptyIfNull(incomingParking.getParkingAreas())) {
            String receivedId = area.getNetexId();
            if (receivedId == null || !parkingRepository.isAreaOfOtherParking(receivedId, parkingNetexId)) {
                continue;
            }
            String ownId = existingParking == null ? null : CollectionUtils.emptyIfNull(existingParking.getParkingAreas()).stream()
                    .filter(existingArea -> existingArea.getOriginalIds().contains(receivedId))
                    .map(ParkingArea::getNetexId)
                    .findFirst().orElse(null);
            logger.warn("Parking area {} belongs to another parking than {}, using {}", receivedId, parkingNetexId, ownId != null ? ownId : "a new id");
            area.getOriginalIds().add(receivedId);
            area.setNetexId(ownId);
        }
    }

    private String extractIdLocal(Parking parking) {
        if (parking == null || parking.getKeyValues() == null) {
            return null;
        }

        Value idLocalValueObject = parking.getKeyValues().get("id_local");

        if (idLocalValueObject != null) {
            return idLocalValueObject.getItems().stream().findFirst().orElse(null);
        }

        return null;
    }

    private void resolveAndFixParentSiteRef(Parking parking) {
        if (parking != null && parking.getParentSiteRef() != null) {
            DataManagedObjectStructure referencedStopPlace = referenceResolver.resolve(parking.getParentSiteRef());
            parking.getParentSiteRef().setRef(referencedStopPlace.getNetexId());
        }
    }


    public Parking handleCompletelyNewParking(Parking incomingParking) {
        // Ignore incoming version. Always set version to 1 for new parkings.
        logger.debug("New parking: {}. Setting version to \"1\"", incomingParking.getName());

        incomingParking = parkingVersionedSaverService.saveNewVersion(incomingParking);
        return updateCache(incomingParking);
    }

    public Parking handleAlreadyExistingParking(Parking existingParking, Parking incomingParking) {
        logger.debug("Found existing parking {} from incoming {}", existingParking, incomingParking);

        Parking copyParking = versionCreator.createCopy(existingParking, Parking.class);
        String netexId = copyParking.getNetexId();

        boolean keyValuesChanged = mergingUtils.updateKeyValues(copyParking, incomingParking, netexId);

        boolean fieldsChanged = replaceNetexFields(copyParking, incomingParking, netexId);
        boolean hasPostalAddressChanged = updatePostalAddress(copyParking, incomingParking);

        boolean availabilityConditionsChanged = updateAvailabilityConditions(copyParking, incomingParking);
        boolean typeOfPaymentMethodsChanged = updateTypeOfPaymentMethods(copyParking, incomingParking);

        boolean propertiesChanged = false;
        List<ParkingProperties> copyParkingProperty = new ArrayList<>();
        if (incomingParking.getParkingProperties() != null && (!new HashSet<>(copyParking.getParkingProperties()).containsAll(incomingParking.getParkingProperties()) ||
                !new HashSet<>(incomingParking.getParkingProperties()).containsAll(copyParking.getParkingProperties()))) {

            copyParking.getParkingProperties().clear();
            for (ParkingProperties property : incomingParking.getParkingProperties()) {
                copyParkingProperty.add(parkingPropertiesVersionedSaverService.saveNewVersion(property));
            }
            copyParking.getParkingProperties().addAll(copyParkingProperty);
            logger.info("Updated parking properties to {} for parking {}", copyParking.getParkingProperties(), copyParking);
            propertiesChanged = true;
        }

        boolean accessibilityChanged = false;
        if (incomingParking.getAccessibilityAssessment() != null) {
            mergingUtils.updateAccessibilityAccessment(copyParking, incomingParking, netexId);
            accessibilityChanged = true;
        }

        boolean areasChanged = false;
        List<ParkingArea> copyParkingAreas = new ArrayList<>();
        if (incomingParking.getParkingAreas() != null &&
                (!new HashSet<>(copyParking.getParkingAreas()).containsAll(incomingParking.getParkingAreas()) ||
                        !new HashSet<>(incomingParking.getParkingAreas()).containsAll(copyParking.getParkingAreas()))) {

            copyParking.getParkingAreas().clear();

            for (ParkingArea area : incomingParking.getParkingAreas()) {
                copyParkingAreas.add(parkingAreasVersionedSaverService.saveNewVersion(area));
            }
            copyParking.getParkingAreas().addAll(copyParkingAreas);
            logger.info("Updated areas to {} for parking {}", copyParking.getParkingAreas(), copyParking);
            areasChanged = true;
        }

        boolean transportTypesChanged = updateTransportTypes(copyParking, incomingParking);
        boolean passengerEntrancesChanged = updatePassengerEntrances(copyParking, incomingParking);

        boolean entrancesChanged = false;
        List<ParkingEntrance> copyParkingEntrance = new ArrayList<>();
        if (incomingParking.getVehicleEntrances() != null &&
                (!new HashSet<>(copyParking.getVehicleEntrances()).containsAll(incomingParking.getVehicleEntrances()) ||
                        !new HashSet<>(incomingParking.getVehicleEntrances()).containsAll(copyParking.getVehicleEntrances()))) {

            copyParking.getVehicleEntrances().clear();

            for (ParkingEntrance area : incomingParking.getVehicleEntrances()) {
                copyParkingEntrance.add(parkingEntranceVersionedSaverService.saveNewVersion(area));
            }
            copyParking.getVehicleEntrances().addAll(copyParkingEntrance);
            logger.info("Updated entrances to {} for parking {}", copyParking.getVehicleEntrances(), copyParking);
            entrancesChanged = true;
        }

        boolean equipmentChanged = false;
        if (incomingParking.getPlaceEquipments() != null && copyParking.getPlaceEquipments() == null) {
            copyParking.setPlaceEquipments(new PlaceEquipment());
        }
        if (incomingParking.getPlaceEquipments() != null &&
                (!new HashSet<>(copyParking.getPlaceEquipments().getInstalledEquipment()).containsAll(incomingParking.getPlaceEquipments().getInstalledEquipment()) ||
                !new HashSet<>(incomingParking.getPlaceEquipments().getInstalledEquipment()).containsAll(copyParking.getPlaceEquipments().getInstalledEquipment()))) {

            copyParking.getPlaceEquipments().getInstalledEquipment().clear();

            copyParking.setPlaceEquipments(parkingPlaceEquipmentsVersionedSaverService.saveNewVersion(copyParking.getPlaceEquipments()));

            for (InstalledEquipment_VersionStructure cycleStorageEquipment : incomingParking.getPlaceEquipments().getInstalledEquipment()) {
                checkInstalledEquipmentOwner(cycleStorageEquipment, incomingParking.getOrCreateValues("imported-id"));
                copyParking.getPlaceEquipments().getInstalledEquipment().add(parkingInstalledEquipmentsVersionedSaverService.saveNewVersion(cycleStorageEquipment));
            }

            logger.info("Updated equipments to {} for parking {}", copyParking.getPlaceEquipments(), copyParking);
            equipmentChanged = true;
        }

        if (keyValuesChanged || fieldsChanged || propertiesChanged || areasChanged || equipmentChanged || accessibilityChanged ||
                hasPostalAddressChanged || entrancesChanged || passengerEntrancesChanged || availabilityConditionsChanged ||
                typeOfPaymentMethodsChanged || transportTypesChanged) {
            logger.info("Updated existing parking {}. ", copyParking);
            copyParking = parkingVersionedSaverService.saveNewVersion(copyParking);
            return updateCache(copyParking);
        }

        logger.debug("No changes. Returning existing parking {}", existingParking);
        return existingParking;

    }

    private boolean replaceNetexFields(Parking copyParking, Parking incomingParking, String netexId) {
        boolean changed = false;
        if (incomingParking.getValidBetween() != null) {
            changed |= mergingUtils.updateProperty(copyParking.getValidBetween(), incomingParking.getValidBetween(), copyParking::setValidBetween, "valid between", netexId);
        }
        changed |= mergingUtils.updateProperty(copyParking.getName(), incomingParking.getName(), copyParking::setName, "name", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getParkingShortName(), incomingParking.getParkingShortName(), copyParking::setParkingShortName, "short name", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getDescription(), incomingParking.getDescription(), copyParking::setDescription, "description", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getPrivateCode(), incomingParking.getPrivateCode(), copyParking::setPrivateCode, "private code", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getPublicCode(), incomingParking.getPublicCode(), copyParking::setPublicCode, "public code", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getCentroid(), incomingParking.getCentroid(), copyParking::setCentroid, "centroid", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isAllAreasWheelchairAccessible(), incomingParking.isAllAreasWheelchairAccessible(), copyParking::setAllAreasWheelchairAccessible, "all areas wheelchair accessible", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getPublicUse(), incomingParking.getPublicUse(), copyParking::setPublicUse, "public use", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getCovered(), incomingParking.getCovered(), copyParking::setCovered, "covered", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getGated(), incomingParking.getGated(), copyParking::setGated, "gated", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getLighting(), incomingParking.getLighting(), copyParking::setLighting, "lighting", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getImage(), incomingParking.getImage(), copyParking::setImage, "image", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getParkingType(), incomingParking.getParkingType(), copyParking::setParkingType, "type", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getParkingTypeRef(), incomingParking.getParkingTypeRef(), copyParking::setTypeOfParkingRef, "type of parking ref", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getTypeOfParkingName(), incomingParking.getTypeOfParkingName(), copyParking::setTypeOfParkingName, "type of parking name", netexId);
        changed |= replaceList(copyParking.getParkingVehicleTypes(), incomingParking.getParkingVehicleTypes(), "vehicle types", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getParkingLayout(), incomingParking.getParkingLayout(), copyParking::setParkingLayout, "layout", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getNumberOfParkingLevels(), incomingParking.getNumberOfParkingLevels(), copyParking::setNumberOfParkingLevels, "number of parking levels", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getPrincipalCapacity(), incomingParking.getPrincipalCapacity(), copyParking::setPrincipalCapacity, "principal capacity", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getTotalCapacity(), incomingParking.getTotalCapacity(), copyParking::setTotalCapacity, "total capacity", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isOvernightParkingPermitted(), incomingParking.isOvernightParkingPermitted(), copyParking::setOvernightParkingPermitted, "overnight parking permitted", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isProhibitedForHazardousMaterials(), incomingParking.isProhibitedForHazardousMaterials(), copyParking::setProhibitedForHazardousMaterials, "prohibited for hazardous materials", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isRechargingAvailable(), incomingParking.isRechargingAvailable(), copyParking::setRechargingAvailable, "recharging available", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isSecure(), incomingParking.isSecure(), copyParking::setSecure, "secure", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isRealTimeOccupancyAvailable(), incomingParking.isRealTimeOccupancyAvailable(), copyParking::setRealTimeOccupancyAvailable, "real time occupancy available", netexId);
        changed |= mergingUtils.updateProperty(copyParking.isFreeParkingOutOfHours(), incomingParking.isFreeParkingOutOfHours(), copyParking::setFreeParkingOutOfHours, "free parking out of hours", netexId);
        changed |= replaceList(copyParking.getParkingPaymentProcess(), incomingParking.getParkingPaymentProcess(), "payment process", netexId);
        changed |= replaceList(copyParking.getParkingPaymentMethods(), incomingParking.getParkingPaymentMethods(), "payment methods", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getDefaultCurrency(), incomingParking.getDefaultCurrency(), copyParking::setDefaultCurrency, "default currency", netexId);
        changed |= replaceList(copyParking.getCurrenciesAccepted(), incomingParking.getCurrenciesAccepted(), "currencies accepted", netexId);
        if (!new HashSet<>(incomingParking.getCardsAccepted()).equals(new HashSet<>(copyParking.getCardsAccepted()))) {
            copyParking.setCardsAccepted(incomingParking.getCardsAccepted());
            logger.info("Updated cards accepted to {} for parking {}", copyParking.getCardsAccepted(), copyParking);
            changed = true;
        }
        changed |= mergingUtils.updateProperty(copyParking.getParkingReservation(), incomingParking.getParkingReservation(), copyParking::setParkingReservation, "parking reservation", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getBookingUrl(), incomingParking.getBookingUrl(), copyParking::setBookingUrl, "booking url", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getUrl(), incomingParking.getUrl(), copyParking::setUrl, "url", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getPaymentByMobile(), incomingParking.getPaymentByMobile(), copyParking::setPaymentByMobile, "payment by mobile", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getTopographicPlaceRefId(), incomingParking.getTopographicPlaceRefId(), copyParking::setTopographicPlaceRefId, "topographic place ref", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getParentParkingRef(), incomingParking.getParentParkingRef(), copyParking::setParentParkingRef, "parent zone ref", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getAddress(), incomingParking.getAddress(), copyParking::setAddress, "address", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getInsee(), incomingParking.getInsee(), copyParking::setInsee, "insee", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getSiret(), incomingParking.getSiret(), copyParking::setSiret, "owner siret", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getOwnerName(), incomingParking.getOwnerName(), copyParking::setOwnerName, "owner name", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getOwnerOrganisationType(), incomingParking.getOwnerOrganisationType(), copyParking::setOwnerOrganisationType, "owner organisation type", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getOperator(), incomingParking.getOperator(), copyParking::setOperator, "operator", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getOperatorSiret(), incomingParking.getOperatorSiret(), copyParking::setOperatorSiret, "operator siret", netexId);
        changed |= mergingUtils.updateProperty(copyParking.getOperatorOrganisationType(), incomingParking.getOperatorOrganisationType(), copyParking::setOperatorOrganisationType, "operator organisation type", netexId);
        if (incomingParking.getParentSiteRef() != null) {
            changed |= mergingUtils.updateProperty(copyParking.getParentSiteRef(), incomingParking.getParentSiteRef(), copyParking::setParentSiteRef, "parent site ref", netexId);
        }
        if (!incomingParking.getResponsibilityRoles().isEmpty()
                && !Objects.equals(copyParking.getResponsibilityRoles(), incomingParking.getResponsibilityRoles())) {
            copyParking.getResponsibilityRoles().clear();
            copyParking.getResponsibilityRoles().addAll(incomingParking.getResponsibilityRoles());
            logger.info("Updated responsibility roles for {}", netexId);
            changed = true;
        }
        if (!incomingParking.getValidityTriggers().isEmpty()
                && !Objects.equals(copyParking.getValidityTriggers(), incomingParking.getValidityTriggers())) {
            copyParking.getValidityTriggers().clear();
            copyParking.getValidityTriggers().addAll(incomingParking.getValidityTriggers());
            logger.info("Updated validity triggers for {}", netexId);
            changed = true;
        }
        if (CollectionUtils.isNotEmpty(incomingParking.getAdjacentSites())
                && !Objects.equals(copyParking.getAdjacentSites(), incomingParking.getAdjacentSites())) {
            copyParking.getAdjacentSites().clear();
            copyParking.getAdjacentSites().addAll(CollectionUtils.emptyIfNull(incomingParking.getAdjacentSites()));
            logger.info("Updated adjacent sites for {}", netexId);
            changed = true;
        }
        return changed;
    }

    private <T> boolean replaceList(List<T> existingValues, List<T> incomingValues, String field, String netexId) {
        if (CollectionUtils.isEmpty(incomingValues)
                || (new HashSet<>(existingValues).equals(new HashSet<>(incomingValues)) && existingValues.size() == incomingValues.size())) {
            return false;
        }
        existingValues.clear();
        existingValues.addAll(incomingValues);
        logger.info("Updated {} for {}", field, netexId);
        return true;
    }

    private boolean updateTransportTypes(Parking copyParking, Parking incomingParking) {
        Set<String> existing = transportTypesSignature(copyParking.getTransportTypes());
        Set<String> incoming = transportTypesSignature(incomingParking.getTransportTypes());
        if (incoming.isEmpty() || existing.equals(incoming)) {
            return false;
        }
        if (copyParking.getTransportTypes() == null) {
            copyParking.setTransportTypes(new ArrayList<>());
        }
        copyParking.getTransportTypes().clear();
        copyParking.getTransportTypes().addAll(CollectionUtils.emptyIfNull(incomingParking.getTransportTypes()));
        logger.info("Updated transport types for parking {}", copyParking);
        return true;
    }

    private Set<String> transportTypesSignature(List<TransportType> transportTypes) {
        return CollectionUtils.emptyIfNull(transportTypes).stream()
                .map(transportType -> transportType.getOriginalIds() + ";" + transportType.getNetexId() + ";"
                        + (transportType.getName() != null ? transportType.getName().getValue() : null) + ";"
                        + transportType.getTransportMode() + ";" + transportType.getFuelType())
                .collect(Collectors.toSet());
    }

    private boolean updatePassengerEntrances(Parking copyParking, Parking incomingParking) {
        if (incomingParking.getPassengerEntrances().isEmpty()) {
            return false;
        }
        copyParking.getPassengerEntrances().clear();
        for (ParkingEntrance entrance : incomingParking.getPassengerEntrances()) {
            copyParking.getPassengerEntrances().add(parkingEntranceVersionedSaverService.saveNewVersion(entrance));
        }
        logger.info("Updated passenger entrances for parking {}", copyParking);
        return true;
    }

    private boolean updateAvailabilityConditions(Parking copyParking, Parking incomingParking) {
        if (MergingUtils.availabilityConditionsSignature(copyParking.getAvailabilityConditions()).equals(MergingUtils.availabilityConditionsSignature(incomingParking.getAvailabilityConditions()))) {
            return false;
        }
        copyParking.setAvailabilityConditions(new HashSet<>(CollectionUtils.emptyIfNull(incomingParking.getAvailabilityConditions())));
        logger.info("Updated availability conditions for parking {}", copyParking);
        return true;
    }

    private boolean updateTypeOfPaymentMethods(Parking copyParking, Parking incomingParking) {
        if (typeOfPaymentMethodsSignature(copyParking.getTypeOfPaymentMethods()).equals(typeOfPaymentMethodsSignature(incomingParking.getTypeOfPaymentMethods()))) {
            return false;
        }
        if (copyParking.getTypeOfPaymentMethods() == null) {
            copyParking.setTypeOfPaymentMethods(new ArrayList<>());
        }
        copyParking.getTypeOfPaymentMethods().clear();
        copyParking.getTypeOfPaymentMethods().addAll(CollectionUtils.emptyIfNull(incomingParking.getTypeOfPaymentMethods()));
        logger.info("Updated types of payment method for parking {}", copyParking);
        return true;
    }

    private Set<String> typeOfPaymentMethodsSignature(List<TypeOfPaymentMethod> typeOfPaymentMethods) {
        return CollectionUtils.emptyIfNull(typeOfPaymentMethods).stream()
                .map(typeOfPaymentMethod -> typeOfPaymentMethod.getNetexId() + ";" + typeOfPaymentMethod.getPaymentMethod())
                .collect(Collectors.toSet());
    }

    private boolean updatePostalAddress(Parking copyParking, Parking incomingParking) {
        PostalAddress incoming = incomingParking.getPostalAddress();
        if (incoming == null) {
            return false;
        }
        if (copyParking.getPostalAddress() == null) {
            copyParking.setPostalAddress(incoming);
            return true;
        }
        PostalAddress existing = copyParking.getPostalAddress();
        String netexId = copyParking.getNetexId();
        boolean changed = mergingUtils.updateProperty(existing.getPostalRegion(), incoming.getPostalRegion(), existing::setPostalRegion, "postal region", netexId);
        changed |= mergingUtils.updateProperty(existing.getTown(), incoming.getTown(), existing::setTown, "town", netexId);
        changed |= mergingUtils.updateProperty(existing.getStreet(), incoming.getStreet(), existing::setStreet, "street", netexId);
        changed |= mergingUtils.updateProperty(existing.getPostCode(), incoming.getPostCode(), existing::setPostCode, "post code", netexId);
        changed |= mergingUtils.updateProperty(existing.getAddressLine2(), incoming.getAddressLine2(), existing::setAddressLine2, "address line 2", netexId);
        changed |= mergingUtils.updateProperty(existing.getHouseNumber(), incoming.getHouseNumber(), existing::setHouseNumber, "house number", netexId);
        changed |= mergingUtils.updateProperty(existing.getBuildingName(), incoming.getBuildingName(), existing::setBuildingName, "building name", netexId);
        changed |= mergingUtils.updateProperty(existing.getSuburb(), incoming.getSuburb(), existing::setSuburb, "suburb", netexId);
        changed |= mergingUtils.updateProperty(existing.getPostCodeExtension(), incoming.getPostCodeExtension(), existing::setPostCodeExtension, "post code extension", netexId);
        changed |= mergingUtils.updateProperty(existing.getCountryRef(), incoming.getCountryRef(), existing::setCountryRef, "country ref", netexId);
        changed |= mergingUtils.updateProperty(existing.getCountryName(), incoming.getCountryName(), existing::setCountryName, "country name", netexId);
        return changed;
    }

    private Parking updateCache(Parking parking) {
        // Keep the attached parking reference in case it is merged.

        parkingFromOriginalIdFinder.update(parking);
        nearbyParkingFinder.update(parking);
        logger.info("Saved parking {}", parking);
        return parking;
    }

    private void checkInstalledEquipmentOwner(InstalledEquipment_VersionStructure cycleStorageEquipment, Set<String> incommingParkingImportedIds) {

        if (CollectionUtils.isEmpty(incommingParkingImportedIds)){
            return;
        }

        Optional<String> incomingParkingIdOpt = incommingParkingImportedIds.stream()
                .filter(id -> id.split(":").length > 2)
                .findFirst();

        if (incomingParkingIdOpt.isEmpty()){
            return;
        }
        String incomingParkingId = incomingParkingIdOpt.get();


        Set<String> existingParkingsRelatedToPlaceEquipment = parkingRepository.findNetexIdsByPlaceEquipmentId(cycleStorageEquipment.getNetexId());
        if (CollectionUtils.isNotEmpty(existingParkingsRelatedToPlaceEquipment)){
            for (String existingParking : existingParkingsRelatedToPlaceEquipment) {
                if (!existingParking.equals(incomingParkingId)){
                    logger.error("PlaceEquipment/Parking mismatch");
                    logger.error("PlaceEquipment:{}", cycleStorageEquipment.getNetexId());
                    logger.error("associated to parking in DB: {}",existingParking);
                    logger.error("associated to parking in File:{}",incomingParkingId);
                }
            }
        }
    }


    private Parking findNearbyOrExistingParking(Parking newParking) {
        final Parking existingParking = parkingFromOriginalIdFinder.find(newParking);
        if (existingParking != null) {
            return existingParking;
        }

        if (newParking.getName() != null) {
            final Parking nearbyParking = nearbyParkingFinder.find(newParking);
            if (nearbyParking != null) {
                logger.debug("Found nearby parking with name: {}, id: {}", nearbyParking.getName(), nearbyParking.getNetexId());
                return nearbyParking;
            }
        }
        return null;
    }

}
