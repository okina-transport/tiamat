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

package org.rutebanken.tiamat.rest.graphql.fetchers;

import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import io.micrometer.core.instrument.util.StringUtils;
import org.locationtech.jts.geom.Point;
import org.rutebanken.helper.organisation.ReflectionAuthorizationService;
import org.rutebanken.tiamat.auth.UsernameFetcher;
import org.rutebanken.tiamat.changelog.LoggingService;
import org.rutebanken.tiamat.externalapis.DtoGeocode;
import org.rutebanken.tiamat.importer.ImporterUtils;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.repository.PointOfInterestClassificationRepository;
import org.rutebanken.tiamat.repository.PointOfInterestFacilitySetRepository;
import org.rutebanken.tiamat.repository.PointOfInterestRepository;
import org.rutebanken.tiamat.rest.graphql.mappers.GeometryMapper;
import org.rutebanken.tiamat.rest.graphql.mappers.GroupOfEntitiesMapper;
import org.rutebanken.tiamat.rest.graphql.mappers.ValidBetweenMapper;
import org.rutebanken.tiamat.versioning.VersionCreator;
import org.rutebanken.tiamat.versioning.save.PointOfInterestVersionedSaverService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

import static org.rutebanken.helper.organisation.AuthorizationConstants.ROLE_EDIT_STOPS;
import static org.rutebanken.tiamat.rest.graphql.GraphQLNames.*;

@Service("pointOfInterestUpdater")
@Transactional
class PointOfInterestUpdater implements DataFetcher {

    private static final Logger logger = LoggerFactory.getLogger(PointOfInterestUpdater.class);
    private static final String FACILITY_FULL_DAY = "Journée";
    private static final String FACILITY_HALF_DAY = "Demi journée";
    private static final ZoneId OPENING_HOURS_ZONE = ZoneId.of("Europe/Paris");
    @Autowired
    private PointOfInterestRepository pointOfInterestRepository;
    @Autowired
    private PointOfInterestVersionedSaverService pointOfInterestVersionedSaverService;
    @Autowired
    private PointOfInterestClassificationRepository pointOfInterestClassificationRepository;
    @Autowired
    private PointOfInterestFacilitySetRepository pointOfInterestFacilitySetRepository;
    @Autowired
    private GeometryMapper geometryMapper;
    @Autowired
    private ReflectionAuthorizationService authorizationService;
    @Autowired
    private ValidBetweenMapper validBetweenMapper;
    @Autowired
    private VersionCreator versionCreator;
    @Autowired
    private GroupOfEntitiesMapper groupOfEntitiesMapper;
    @Autowired
    private LoggingService loggingService;
    @Autowired
    private UsernameFetcher usernameFetcher;

    @Override
    public Object get(DataFetchingEnvironment environment) {

        List<Map> input = environment.getArgument(OUTPUT_TYPE_POINT_OF_INTEREST);
        List<PointOfInterest> pointsOfInterest = null;
        if (input != null) {
            pointsOfInterest = input.stream()
                    .map(this::createOrUpdatePointOfInterest)
                    .collect(Collectors.toList());
        }
        return pointsOfInterest;
    }

    private PointOfInterest createOrUpdatePointOfInterest(Map input) {
        PointOfInterest updatedPointOfInterest;
        PointOfInterest existingVersion = null;
        String id = (String) input.get(ID);
        if (id != null) {
            Optional<PointOfInterest> optionalPointOfInterest = pointOfInterestRepository.findById(Long.valueOf(id));

            if (optionalPointOfInterest.isPresent()) {
                existingVersion = optionalPointOfInterest.get();
                updatedPointOfInterest = versionCreator.createCopy(existingVersion, PointOfInterest.class);
            } else {
                throw new IllegalArgumentException(
                        String.format("Attempting to update Point of Interest [id = %s], but Point of Interest does not exist.", id)
                );
            }
        } else {
            logger.info("Creating new PointOfInterest");
            updatedPointOfInterest = new PointOfInterest();
        }

        String user = usernameFetcher.getUserNameForAuthenticatedUser();

        boolean isUpdated = populatePointOfInterest(input, updatedPointOfInterest);
        if (isUpdated) {
            authorizationService.assertAuthorized(ROLE_EDIT_STOPS, Arrays.asList(existingVersion, updatedPointOfInterest));

            logger.info("Saving new version of point of interest {}", updatedPointOfInterest);
            assignOpeningHoursIds(updatedPointOfInterest);
            updatedPointOfInterest = pointOfInterestVersionedSaverService.saveNewVersion(updatedPointOfInterest);
            // En création, le netex_id du POI n'est connu qu'après la sauvegarde : les ids des horaires sont
            // alors complétés sur l'entité managée et persistés au commit de la transaction.
            assignOpeningHoursIds(updatedPointOfInterest);

            logPOI(existingVersion, user, updatedPointOfInterest);

            return updatedPointOfInterest;
        } else {
            logger.info("No changes - Point Of Interest [id = {}] NOT updated", id);
        }

        logPOI(existingVersion, user, updatedPointOfInterest);

        return existingVersion;
    }

    private void logPOI(PointOfInterest existingVersion, String user, PointOfInterest updatedPointOfInterest) {
        if (existingVersion != null) {
            loggingService.logPOIUpdate(user, existingVersion, updatedPointOfInterest);
        } else {
            loggingService.logPOICreation(user, updatedPointOfInterest);
        }
    }

    private boolean populatePointOfInterest(Map input, PointOfInterest updatedPointOfInterest) {
        boolean isUpdated = false;
        if (input.get(VALID_BETWEEN) != null) {
            updatedPointOfInterest.setValidBetween(validBetweenMapper.map((Map) input.get(VALID_BETWEEN)));
            isUpdated = true;
        }

        if (input.get(GEOMETRY) != null) {
            Point geoJsonPoint = geometryMapper.createGeoJsonPoint((Map) input.get(GEOMETRY));
            isUpdated = isUpdated || (!geoJsonPoint.equals(updatedPointOfInterest.getCentroid()));
            updatedPointOfInterest.setCentroid(geoJsonPoint);

            try {
                DtoGeocode dtoGeocode = ImporterUtils.getGeocodeDataByReverseGeocoding(geoJsonPoint.getCoordinate().x, geoJsonPoint.getCoordinate().y);
                if (StringUtils.isNotEmpty(dtoGeocode.getAddress())) {
                    updatedPointOfInterest.setAddress(dtoGeocode.getAddress());
                }

                if (StringUtils.isNotEmpty(dtoGeocode.getCity())) {
                    updatedPointOfInterest.setCity(dtoGeocode.getCity());
                }

                if (StringUtils.isNotEmpty(dtoGeocode.getCity())) {
                    updatedPointOfInterest.setPostalCode(dtoGeocode.getPostCode());
                }

                if (StringUtils.isNotEmpty(dtoGeocode.getCityCode())) {
                    updatedPointOfInterest.setInseeCode(dtoGeocode.getCityCode());
                }
            } catch (Exception e) {
                logger.error("Unable to get zip code for poi:" + updatedPointOfInterest.getNetexId());
            }
        }

        if (input.get(PARENT_SITE_REF) != null) {
            SiteRefStructure parentSiteRef = new SiteRefStructure();
            parentSiteRef.setRef((String) input.get(PARENT_SITE_REF));

            isUpdated = isUpdated || (!parentSiteRef.equals(updatedPointOfInterest.getParentSiteRef()));

            updatedPointOfInterest.setParentSiteRef(parentSiteRef);
        }

        if (input.get(POI_FACILITY_SET) != null) {
            Map facilitySet = (Map) input.get(POI_FACILITY_SET);

            if (facilitySet.containsKey("ticketingFacility")) {
                TicketingFacilityEnumeration ticketingFacility = (TicketingFacilityEnumeration) facilitySet.get("ticketingFacility");
                TicketingServiceFacilityEnumeration ticketingServiceFacility = (TicketingServiceFacilityEnumeration) facilitySet.get("ticketingServiceFacility");
                PointOfInterestFacilitySet existingFacilitySet = pointOfInterestFacilitySetRepository.findFirstByNetexIdOrderByVersionDesc(updatedPointOfInterest.getPointOfInterestFacilitySet().getNetexId());

                if (existingFacilitySet != null && !existingFacilitySet.getTicketingFacility().equals(ticketingFacility)) {
                    existingFacilitySet.setTicketingFacility(ticketingFacility);
                    isUpdated = true;
                }

                if (existingFacilitySet != null && !existingFacilitySet.getTicketingServiceFacility().equals(ticketingServiceFacility)) {
                    existingFacilitySet.setTicketingServiceFacility(ticketingServiceFacility);
                    isUpdated = true;
                }
                updatedPointOfInterest.setPointOfInterestFacilitySet(existingFacilitySet);
            }

        }

        if (input.get(POI_CLASSIFICATIONS) != null) {
            //Pour le moment la maj des classifications n'est pas possible => on garde la liste existante

            Set<PointOfInterestClassification> existingPointOfInterestClassifications = new HashSet<>();
            for (PointOfInterestClassification updatedClassification : updatedPointOfInterest.getClassifications()) {
                PointOfInterestClassification existingClassification = pointOfInterestClassificationRepository.findFirstByNetexIdOrderByVersionDesc(updatedClassification.getNetexId());
                if (existingClassification != null) {
                    existingPointOfInterestClassifications.add(existingClassification);
                }
            }
            updatedPointOfInterest.setClassifications(existingPointOfInterestClassifications);
        }

        if (input.get(POI_OPENING_HOURS) != null) {
            PointOfInterestOpeningHours pointOfInterestOpeningHours = mapPointOfInterestExistingHours((Map) input.get(POI_OPENING_HOURS));
            updatedPointOfInterest.setPointOfInterestOpeningHours(pointOfInterestOpeningHours);
            isUpdated = true;
        }

        isUpdated = isUpdated | groupOfEntitiesMapper.populate(input, updatedPointOfInterest);

        return isUpdated;
    }

    private PointOfInterestOpeningHours mapPointOfInterestExistingHours(Map<String, Object> pointOfInterestValidityConditionSet) {

        PointOfInterestOpeningHours pointOfInterestOpeningHours = new PointOfInterestOpeningHours();
        Set<DayType> dayTypes = pointOfInterestValidityConditionSet.entrySet().stream()
                .map(entry -> {
                    DayType dayType = new DayType();
                    Set<TimeBand> timeBands = new HashSet<>();
                    DayOfWeekEnumeration dayOfWeek = DayOfWeekEnumeration.fromValue(entry.getKey());
                    dayType.setDaysOfWeek(List.of(dayOfWeek));
                    Map<?, ?> value = (Map<?, ?>) entry.getValue();
                    Object facility = value.get("facility");
                    if (FACILITY_FULL_DAY.equals(facility)) {
                        addTimeBandIfComplete(timeBands, dayOfWeek, value.get("startTime"), value.get("endTime"));
                    } else if (FACILITY_HALF_DAY.equals(facility)) {
                        addTimeBandIfComplete(timeBands, dayOfWeek, value.get("startTimeAm"), value.get("endTimeAm"));
                        addTimeBandIfComplete(timeBands, dayOfWeek, value.get("startTimePm"), value.get("endTimePm"));
                    }
                    dayType.setTimeBand(timeBands);
                    return dayType;
                }).collect(Collectors.toSet());

        pointOfInterestOpeningHours.setDaysType(dayTypes);
        return pointOfInterestOpeningHours;
    }

    /**
     * Ajoute une plage horaire uniquement si l'heure de début et l'heure de fin sont renseignées.
     * Si aucune des deux n'est renseignée, la plage est ignorée.
     * Si une seule des deux est renseignée, la saisie est incohérente : une exception est levée.
     */
    static void addTimeBandIfComplete(Set<TimeBand> timeBands, DayOfWeekEnumeration dayOfWeek, Object startTime, Object endTime) {
        LocalTime start = parseTime(startTime);
        LocalTime end = parseTime(endTime);
        if (start == null && end == null) {
            return;
        }
        if (start == null || end == null) {
            throw new IllegalArgumentException("Opening hours for " + dayOfWeek.value()
                    + " must have both a start time and an end time (start: " + startTime + ", end: " + endTime + ")");
        }
        TimeBand timeBand = new TimeBand();
        timeBand.setStartTime(start);
        timeBand.setEndTime(end);
        timeBands.add(timeBand);
    }

    /**
     * Accepte une heure seule (HH:mm, HH:mm:ss) ou une date-heure ISO 8601 avec fuseau
     * (ex. 2026-12-04T09:44:14.616Z, envoyée par Abzu), convertie en heure locale française.
     */
    static LocalTime parseTime(Object time) {
        if (time == null || StringUtils.isBlank(time.toString())) {
            return null;
        }
        String value = time.toString().trim();
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            return OffsetDateTime.parse(value).atZoneSameInstant(OPENING_HOURS_ZONE).toLocalTime();
        }
    }

    /**
     * Construit les netex ids des DayType / TimeBand à partir du netex_id du POI.
     * Ne fait rien tant que le POI n'a pas de netex_id (création avant sauvegarde).
     */
    private void assignOpeningHoursIds(PointOfInterest pointOfInterest) {
        PointOfInterestOpeningHours openingHours = pointOfInterest.getPointOfInterestOpeningHours();
        String poiNetexId = pointOfInterest.getNetexId();
        if (openingHours == null || openingHours.getDaysType() == null || poiNetexId == null) {
            return;
        }
        String poiIdSuffix = poiNetexId.substring(poiNetexId.lastIndexOf(':') + 1);

        for (DayType dayType : openingHours.getDaysType()) {
            if (dayType.getDaysOfWeek() == null || dayType.getDaysOfWeek().isEmpty()) {
                continue;
            }
            String day = dayType.getDaysOfWeek().get(0).value();
            dayType.setNetexId("FR:DayType:" + day + "_" + poiIdSuffix);

            List<TimeBand> timeBands = dayType.getTimeBand().stream()
                    .sorted(Comparator.comparing(TimeBand::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            for (int i = 0; i < timeBands.size(); i++) {
                String suffix = timeBands.size() == 1 ? "" : (i == 0 ? "_am" : "_pm");
                timeBands.get(i).setNetexId(createTimeBandId(day, suffix, poiIdSuffix));
            }
        }
    }

    private String createTimeBandId(String day, String suffix, String poiNetexId) {
        return "FR:TimeBand:" + day + suffix + "_" + poiNetexId;
    }
}
