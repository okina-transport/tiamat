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

package org.rutebanken.tiamat.netex.mapping.mapper;

import jakarta.xml.bind.JAXBElement;
import ma.glasnost.orika.CustomMapper;
import ma.glasnost.orika.MappingContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.rutebanken.netex.model.*;
import org.rutebanken.netex.model.AvailabilityCondition;
import org.rutebanken.netex.model.DayOfWeekEnumeration;
import org.rutebanken.netex.model.DayType;
import org.rutebanken.netex.model.EntranceEnumeration;
import org.rutebanken.netex.model.GatedEnumeration;
import org.rutebanken.netex.model.GroupOfEntities_VersionStructure;
import org.rutebanken.netex.model.HolidayTypeEnumeration;
import org.rutebanken.netex.model.IanaCountryTldEnumeration;
import org.rutebanken.netex.model.LightingEnumeration;
import org.rutebanken.netex.model.MultilingualString;
import org.rutebanken.netex.model.Parking;
import org.rutebanken.netex.model.ParkingArea;
import org.rutebanken.netex.model.ParkingAreas_RelStructure;
import org.rutebanken.netex.model.ParkingBay;
import org.rutebanken.netex.model.ParkingBays_RelStructure;
import org.rutebanken.netex.model.ParkingEntranceForVehicles;
import org.rutebanken.netex.model.ParkingEntrancesForVehicles_RelStructure;
import org.rutebanken.netex.model.PaymentByMobileStructure;
import org.rutebanken.netex.model.PaymentMethodEnumeration;
import org.rutebanken.netex.model.PostalAddress;
import org.rutebanken.netex.model.PrivateCodeStructure;
import org.rutebanken.netex.model.SiteEntrances_RelStructure;
import org.rutebanken.netex.model.SiteRefStructure;
import org.rutebanken.netex.model.TopographicPlaceRefStructure;
import org.rutebanken.netex.model.ValidBetween;
import org.rutebanken.netex.model.VersionOfObjectRefStructure;
import org.rutebanken.tiamat.importer.ImporterUtils;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.netex.NetexUtils;

import java.math.BigInteger;
import java.time.LocalTime;
import java.util.*;

import static org.rutebanken.tiamat.netex.id.NetexIdHelper.*;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.ORIGINAL_ID_KEY;

public class ParkingMapper extends CustomMapper<Parking, org.rutebanken.tiamat.model.Parking> {

    private static final ObjectFactory netexObjectFactory = new ObjectFactory();

    private static final javax.xml.datatype.DatatypeFactory DATATYPE_FACTORY = javax.xml.datatype.DatatypeFactory.newDefaultInstance();


    private final String superId;

    public ParkingMapper(String superId) {
        this.superId = superId;
    }

    private static void mapAppDownloadUrl(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking) {
        if (StringUtils.isNotBlank(tiamatParking.getRentalUriAndroid())) {
            PaymentByMobileStructure paymentByMobileStructure = new PaymentByMobileStructure();
            paymentByMobileStructure.setPaymentAppDownloadUrl(tiamatParking.getRentalUriAndroid());
            netexParking.setPaymentByMobile(paymentByMobileStructure);
        } else if (StringUtils.isNotBlank(tiamatParking.getRentalUriIos())) {
            PaymentByMobileStructure paymentByMobileStructure = new PaymentByMobileStructure();
            paymentByMobileStructure.setPaymentAppDownloadUrl(tiamatParking.getRentalUriIos());
            netexParking.setPaymentByMobile(paymentByMobileStructure);
        }
    }

    private void mapAddress(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking) {
        org.rutebanken.tiamat.model.PostalAddress tiamatPostalAddress = tiamatParking.getPostalAddress();
        if (tiamatParking.getInsee() == null && tiamatParking.getAddress() == null && tiamatPostalAddress == null) {
            netexParking.setPostalAddress(null);
            return;
        }

        PostalAddress netexPostalAddress = tiamatPostalAddress != null ?
                mapperFacade.map(tiamatPostalAddress, PostalAddress.class) : new PostalAddress();
        netexPostalAddress.setId(tiamatPostalAddress != null && StringUtils.isNotBlank(tiamatPostalAddress.getNetexId()) ?
                tiamatPostalAddress.getNetexId() :
                superId + ":PostalAddress:" + (tiamatParking.getId() != null ? tiamatParking.getId() : UUID.randomUUID()));
        netexPostalAddress.setVersion("any");
        if (StringUtils.isNotBlank(tiamatParking.getAddress())) {
            MultilingualString addressLine1 = new MultilingualString();
            addressLine1.setValue(tiamatParking.getAddress());
            netexPostalAddress.setAddressLine1(addressLine1);
        }
        if (tiamatParking.getInsee() != null) {
            netexPostalAddress.setPostalRegion(tiamatParking.getInsee());
        }
        netexParking.setPostalAddress(netexPostalAddress);
    }

    private static String getParkingSuperId(org.rutebanken.tiamat.model.Parking parking) {
        if (StringUtils.isNotBlank(parking.getNetexId()) && parking.getNetexId().split(":").length == 3){
            return parking.getNetexId().split(":")[0];
        }
        return "MOBIITI";
    }

    private static void mapPaymentMethodBtoA(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking) {
        netexParking.getPaymentMethods().clear();
        if (CollectionUtils.isNotEmpty(tiamatParking.getParkingPaymentMethods())) {
            for (org.rutebanken.tiamat.model.PaymentMethodEnumeration enumeration : tiamatParking.getParkingPaymentMethods()) {
                netexParking.getPaymentMethods().add(PaymentMethodEnumeration.fromValue(enumeration.value()));
            }
        }
    }

    private static void mapPaymentMethodAtoB(Parking netexParking, org.rutebanken.tiamat.model.Parking tiamatParking) {
        tiamatParking.getParkingPaymentMethods().clear();
        if (CollectionUtils.isNotEmpty(netexParking.getPaymentMethods())) {
            for (var enumeration : netexParking.getPaymentMethods()) {
                tiamatParking.getParkingPaymentMethods().add(org.rutebanken.tiamat.model.PaymentMethodEnumeration.fromValue(enumeration.value()));
            }
        }
    }

    @Override
    public void mapAtoB(Parking netexParking, org.rutebanken.tiamat.model.Parking tiamatParking, MappingContext context) {
        super.mapAtoB(netexParking, tiamatParking, context);

        mapPaymentMethodAtoB(netexParking, tiamatParking);
        mapVehicleEntrancesMethodAtoB(netexParking, tiamatParking);

        tiamatParking.setCardsAccepted(netexParking.getCardsAccepted());
        tiamatParking.setCurrenciesAccepted(new ArrayList<>(CollectionUtils.emptyIfNull(netexParking.getCurrenciesAccepted())));

        if (netexParking.getShortName() != null && StringUtils.isNotBlank(netexParking.getShortName().getValue())) {
            tiamatParking.setParkingShortName(new EmbeddableMultilingualString(netexParking.getShortName().getValue(), netexParking.getShortName().getLang()));
        }

        if (tiamatParking.getPaymentByMobile() != null && tiamatParking.getPaymentByMobile().isEmpty()) {
            tiamatParking.setPaymentByMobile(null);
        }

        if (netexParking.getTopographicPlaceRef() != null) {
            tiamatParking.setTopographicPlaceRefId(StringUtils.trimToNull(netexParking.getTopographicPlaceRef().getRef()));
        }

        if (netexParking.getParentZoneRef() != null) {
            tiamatParking.setParentParkingRef(StringUtils.trimToNull(netexParking.getParentZoneRef().getRef()));
        }

        mapPassengerEntrancesAtoB(netexParking, tiamatParking);

        if (StringUtils.isBlank(tiamatParking.getUrl()) && netexParking.getInfoLinks() != null) {
            netexParking.getInfoLinks().getInfoLink().stream()
                    .map(InfoLinkStructure::getValue)
                    .filter(StringUtils::isNotBlank)
                    .findFirst()
                    .ifPresent(tiamatParking::setUrl);
        }

        if (netexParking.getTypeOfParkingRef() != null) {
            tiamatParking.setTypeOfParkingRef(netexParking.getTypeOfParkingRef().getRef());
        }

        if (netexParking.getParkingAreas() != null &&
                netexParking.getParkingAreas().getParkingAreaRefOrParkingArea_() != null &&
                !netexParking.getParkingAreas().getParkingAreaRefOrParkingArea_().isEmpty()) {
            List<org.rutebanken.tiamat.model.ParkingArea> parkingAreas = mapperFacade.mapAsList(netexParking.getParkingAreas().getParkingAreaRefOrParkingArea_(), org.rutebanken.tiamat.model.ParkingArea.class, context);
            if (!parkingAreas.isEmpty()) {
                tiamatParking.setParkingAreas(parkingAreas);
            }
        }

        if (netexParking.getPostalAddress() != null) {
            tiamatParking.setInsee(netexParking.getPostalAddress().getPostalRegion());
            if (netexParking.getPostalAddress().getAddressLine1() != null
                    && StringUtils.isNotBlank(netexParking.getPostalAddress().getAddressLine1().getValue())) {
                tiamatParking.setAddress(org.rutebanken.tiamat.model.Parking.truncateAddress(netexParking.getPostalAddress().getAddressLine1().getValue()));
            }
            if (StringUtils.isNotEmpty(netexParking.getPostalAddress().getPostCode())) {
                tiamatParking.getPostalAddress().setPostCode(netexParking.getPostalAddress().getPostCode());
            }
        }

        if (tiamatParking.getValidBetween() == null) {
            validBetweenOfValidityConditions(netexParking).ifPresent(tiamatParking::setValidBetween);
        }

        Set<org.rutebanken.tiamat.model.AvailabilityCondition> tiamatAvailabilityConditions = mapAvailabilityConditions(netexParking, Collections.emptyMap(), Collections.emptyMap());
        tiamatParking.setValidityTriggers(mapValidityTriggers(netexParking, Collections.emptyMap()));
        if (CollectionUtils.isNotEmpty(tiamatAvailabilityConditions)) {
            tiamatParking.setAvailabilityConditions(tiamatAvailabilityConditions);
        }

        if (tiamatParking.getCentroid() == null) {
            mapCentroidFromFirstVehicleEntranceMethodAtoB(netexParking, tiamatParking);
        }
    }

    private static Optional<org.rutebanken.tiamat.model.ValidBetween> validBetweenOfValidityConditions(Parking netexParking) {
        if (netexParking.getValidityConditions() == null) {
            return Optional.empty();
        }
        return netexParking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().stream()
                .map(condition -> condition instanceof JAXBElement<?> jaxb ? jaxb.getValue() : condition)
                .filter(condition -> condition instanceof ValidBetween && !(condition instanceof AvailabilityCondition))
                .map(ValidBetween.class::cast)
                .findFirst()
                .map(validBetween -> new org.rutebanken.tiamat.model.ValidBetween(
                        NetexUtils.toInstant(validBetween.getFromDate()), NetexUtils.toInstant(validBetween.getToDate())));
    }

    public static Set<org.rutebanken.tiamat.model.AvailabilityCondition> mapAvailabilityConditions(Parking netexParking,
                                                                                               Map<String, DayType> frameDayTypes,
                                                                                               Map<String, OperatingDay> frameOperatingDays) {
        Set<org.rutebanken.tiamat.model.AvailabilityCondition> tiamatAvailabilityConditions = new HashSet<>();
        if (netexParking.getValidityConditions() == null) {
            return tiamatAvailabilityConditions;
        }

        for (Object validityCondEltObj : CollectionUtils.emptyIfNull(netexParking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_())) {
            if (validityCondEltObj instanceof JAXBElement<?> jaxb && jaxb.getValue() instanceof AvailabilityCondition netexAvailCond) {
                org.rutebanken.tiamat.model.AvailabilityCondition tiamatAvailCondition = new org.rutebanken.tiamat.model.AvailabilityCondition();
                tiamatAvailCondition.setAvailable(Boolean.TRUE.equals(netexAvailCond.isIsAvailable()));
                if (netexAvailCond.getFromDate() != null || netexAvailCond.getToDate() != null) {
                    tiamatAvailCondition.setValidBetween(new org.rutebanken.tiamat.model.ValidBetween(
                            NetexUtils.toInstant(netexAvailCond.getFromDate()), NetexUtils.toInstant(netexAvailCond.getToDate())));
                }
                tiamatAvailCondition.setTimeBands(mapTimeBands(netexAvailCond.getTimebands()));
                mapDayTypes(tiamatAvailCondition, netexAvailCond, frameDayTypes);
                tiamatAvailCondition.setOperatingDays(mapOperatingDays(netexAvailCond.getOperatingDays(), frameOperatingDays));
                tiamatAvailCondition.setImportedId(netexAvailCond.getId());
                if (netexAvailCond.getWithConditionRef() != null && StringUtils.isNotBlank(netexAvailCond.getWithConditionRef().getRef())) {
                    tiamatAvailCondition.setWithConditionRef(netexAvailCond.getWithConditionRef().getRef());
                    tiamatAvailCondition.setWithConditionRefExternal(StringUtils.isNotBlank(netexAvailCond.getWithConditionRef().getVersionRef()));
                }
                tiamatAvailabilityConditions.add(tiamatAvailCondition);
            }
        }
        return tiamatAvailabilityConditions;
    }

    public static List<ValidityTriggerValue> mapValidityTriggers(Parking netexParking, Map<String, ValidityTrigger> frameValidityTriggers) {
        List<ValidityTriggerValue> triggers = new ArrayList<>();
        if (netexParking.getValidityConditions() == null) {
            return triggers;
        }
        Map<String, ValidityTrigger> selected = new LinkedHashMap<>();
        Deque<String> referencedIds = new ArrayDeque<>();
        for (Object condition : CollectionUtils.emptyIfNull(netexParking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_())) {
            Object value = condition instanceof JAXBElement<?> jaxb ? jaxb.getValue() : condition;
            if (value instanceof ValidityTrigger trigger) {
                selected.put(trigger.getId(), trigger);
                addWithConditionRef(trigger.getWithConditionRef(), referencedIds);
            } else if (value instanceof AvailabilityCondition availabilityCondition) {
                addWithConditionRef(availabilityCondition.getWithConditionRef(), referencedIds);
            } else if (value instanceof ValidityConditionRefStructure ref && StringUtils.isNotBlank(ref.getRef())) {
                referencedIds.add(ref.getRef());
            }
        }
        while (!referencedIds.isEmpty()) {
            String referencedId = referencedIds.poll();
            ValidityTrigger trigger = frameValidityTriggers.get(referencedId);
            if (trigger != null && !selected.containsKey(referencedId)) {
                selected.put(referencedId, trigger);
                addWithConditionRef(trigger.getWithConditionRef(), referencedIds);
            }
        }
        selected.values().forEach(trigger -> triggers.add(toTiamatValidityTrigger(trigger)));
        return triggers;
    }

    private static void addWithConditionRef(ValidityConditionRefStructure withConditionRef, Deque<String> referencedIds) {
        if (withConditionRef != null && StringUtils.isNotBlank(withConditionRef.getRef())) {
            referencedIds.add(withConditionRef.getRef());
        }
    }

    private static ValidityTriggerValue toTiamatValidityTrigger(ValidityTrigger netexTrigger) {
        ValidityTriggerValue trigger = new ValidityTriggerValue();
        trigger.setImportedId(netexTrigger.getId());
        trigger.setName(netexTrigger.getName() != null ? StringUtils.trimToNull(netexTrigger.getName().getValue()) : null);
        trigger.setDescription(netexTrigger.getDescription() != null ? StringUtils.trimToNull(netexTrigger.getDescription().getValue()) : null);
        trigger.setPrivateCode(netexTrigger.getPrivateCode() != null ? netexTrigger.getPrivateCode().getValue() : null);
        if (netexTrigger.getTriggerObjectRef() != null) {
            trigger.setTriggerObjectRef(netexTrigger.getTriggerObjectRef().getRef());
            trigger.setTriggerObjectRefNameOfClass(netexTrigger.getTriggerObjectRef().getNameOfRefClass());
        }
        if (netexTrigger.getWithConditionRef() != null && StringUtils.isNotBlank(netexTrigger.getWithConditionRef().getRef())) {
            trigger.setWithConditionRef(netexTrigger.getWithConditionRef().getRef());
            trigger.setWithConditionRefExternal(StringUtils.isNotBlank(netexTrigger.getWithConditionRef().getVersionRef()));
        }
        return trigger;
    }

    private static void mapDayTypes(org.rutebanken.tiamat.model.AvailabilityCondition tiamatAvailCondition, AvailabilityCondition netexAvailCond, Map<String, DayType> frameDayTypes) {

        if (netexAvailCond.getDayTypes() == null || CollectionUtils.isEmpty(netexAvailCond.getDayTypes().getDayTypeRefOrDayType_())) {
            return;
        }
        Set<org.rutebanken.tiamat.model.DayType> tiamatDayTypes = new HashSet<>();

        for (JAXBElement<?> jaxbElement : netexAvailCond.getDayTypes().getDayTypeRefOrDayType_()) {
            DayType netexDayType = null;
            if (jaxbElement.getValue() instanceof DayType inlineDayType) {
                netexDayType = inlineDayType;
            } else if (jaxbElement.getValue() instanceof DayTypeRefStructure dayTypeRef) {
                netexDayType = frameDayTypes.get(dayTypeRef.getRef());
            }
            if (netexDayType != null) {
                tiamatDayTypes.add(mapDayType(netexDayType));
            }
        }

        if (CollectionUtils.isNotEmpty(tiamatDayTypes)) {
            tiamatAvailCondition.setDayTypes(tiamatDayTypes);
        }
    }

    private static List<OperatingDayValue> mapOperatingDays(OperatingDays_RelStructure operatingDays, Map<String, OperatingDay> frameOperatingDays) {
        List<OperatingDayValue> tiamatOperatingDays = new ArrayList<>();
        if (operatingDays == null) {
            return tiamatOperatingDays;
        }
        for (Object operatingDayOrRef : operatingDays.getOperatingDayRefOrOperatingDay()) {
            Object value = operatingDayOrRef instanceof JAXBElement<?> jaxb ? jaxb.getValue() : operatingDayOrRef;
            OperatingDay operatingDay = value instanceof OperatingDay inline ? inline
                    : value instanceof OperatingDayRefStructure ref ? frameOperatingDays.get(ref.getRef()) : null;
            if (operatingDay != null) {
                OperatingDayValue tiamatOperatingDay = new OperatingDayValue();
                tiamatOperatingDay.setCalendarDate(operatingDay.getCalendarDate());
                tiamatOperatingDay.setEarliestTime(operatingDay.getEarliestTime());
                tiamatOperatingDay.setDayLength(operatingDay.getDayLength());
                if (operatingDay.getName() != null) {
                    tiamatOperatingDay.setName(StringUtils.trimToNull(operatingDay.getName().getValue()));
                }
                tiamatOperatingDays.add(tiamatOperatingDay);
            }
        }
        return tiamatOperatingDays;
    }

    private static PropertyOfDayCriteria toCriteria(PropertyOfDay propertyOfDay) {
        PropertyOfDayCriteria criteria = new PropertyOfDayCriteria();
        criteria.setName(propertyOfDay.getName() != null ? StringUtils.trimToNull(propertyOfDay.getName().getValue()) : null);
        criteria.setDescription(propertyOfDay.getDescription() != null ? StringUtils.trimToNull(propertyOfDay.getDescription().getValue()) : null);
        criteria.setWeeksOfMonth(joinValues(propertyOfDay.getWeeksOfMonth(), value -> value));
        criteria.setMonthOfYear(propertyOfDay.getMonthOfYear() != null ?
                StringUtils.removeEnd(propertyOfDay.getMonthOfYear().toXMLFormat(), "--") : null);
        criteria.setDayOfMonth(propertyOfDay.getDayOfMonth() != null ? propertyOfDay.getDayOfMonth().toXMLFormat() : null);
        criteria.setDayOfYear(propertyOfDay.getDayOfYear() != null ? propertyOfDay.getDayOfYear().toXMLFormat() : null);
        if (propertyOfDay.getCountryRef() != null) {
            criteria.setCountryRef(propertyOfDay.getCountryRef().getRef() != null ?
                    propertyOfDay.getCountryRef().getRef().value() : propertyOfDay.getCountryRef().getValue());
        }
        criteria.setSeasons(joinValues(propertyOfDay.getSeasons(), SeasonEnumeration::value));
        criteria.setTides(joinValues(propertyOfDay.getTides(), TideEnumeration::value));
        criteria.setDayEvent(propertyOfDay.getDayEvent() != null ? propertyOfDay.getDayEvent().value() : null);
        criteria.setCrowding(propertyOfDay.getCrowding() != null ? propertyOfDay.getCrowding().value() : null);
        return criteria.isEmpty() ? null : criteria;
    }

    private static void fillNetexPropertyOfDay(PropertyOfDay propertyOfDay, PropertyOfDayCriteria criteria) {
        if (criteria == null) {
            return;
        }
        if (criteria.getName() != null) {
            propertyOfDay.setName(new MultilingualString().withValue(criteria.getName()));
        }
        if (criteria.getDescription() != null) {
            propertyOfDay.setDescription(new MultilingualString().withValue(criteria.getDescription()));
        }
        splitValues(criteria.getWeeksOfMonth()).forEach(propertyOfDay.getWeeksOfMonth()::add);
        propertyOfDay.setMonthOfYear(xmlCalendar(criteria.getMonthOfYear()));
        propertyOfDay.setDayOfMonth(xmlCalendar(criteria.getDayOfMonth()));
        propertyOfDay.setDayOfYear(xmlCalendar(criteria.getDayOfYear()));
        if (criteria.getCountryRef() != null) {
            CountryRefStructure countryRef = new CountryRefStructure();
            try {
                countryRef.setRef(IanaCountryTldEnumeration.fromValue(criteria.getCountryRef()));
            } catch (IllegalArgumentException e) {
                countryRef.setValue(criteria.getCountryRef());
            }
            propertyOfDay.setCountryRef(countryRef);
        }
        splitValues(criteria.getSeasons()).forEach(season -> propertyOfDay.getSeasons().add(SeasonEnumeration.fromValue(season)));
        splitValues(criteria.getTides()).forEach(tide -> propertyOfDay.getTides().add(TideEnumeration.fromValue(tide)));
        if (criteria.getDayEvent() != null) {
            propertyOfDay.setDayEvent(DayEventEnumeration.fromValue(criteria.getDayEvent()));
        }
        if (criteria.getCrowding() != null) {
            propertyOfDay.setCrowding(CrowdingEnumeration.fromValue(criteria.getCrowding()));
        }
    }

    private static <T> String joinValues(List<T> values, java.util.function.Function<T, String> toValue) {
        return CollectionUtils.isEmpty(values) ? null : values.stream().map(toValue).collect(java.util.stream.Collectors.joining(" "));
    }

    private static List<String> splitValues(String values) {
        return StringUtils.isBlank(values) ? List.of() : List.of(values.trim().split("\\s+"));
    }

    private static javax.xml.datatype.XMLGregorianCalendar xmlCalendar(String lexicalValue) {
        return lexicalValue == null ? null : DATATYPE_FACTORY.newXMLGregorianCalendar(lexicalValue);
    }

    private static org.rutebanken.tiamat.model.DayType mapDayType(DayType netexDayType) {
        org.rutebanken.tiamat.model.DayType tiamatDayType = new org.rutebanken.tiamat.model.DayType();
        if (netexDayType.getName() != null && StringUtils.isNotBlank(netexDayType.getName().getValue())) {
            tiamatDayType.setName(new EmbeddableMultilingualString(netexDayType.getName().getValue(), netexDayType.getName().getLang()));
        }
        if (netexDayType.getDescription() != null && StringUtils.isNotBlank(netexDayType.getDescription().getValue())) {
            tiamatDayType.setDescription(new EmbeddableMultilingualString(netexDayType.getDescription().getValue(), netexDayType.getDescription().getLang()));
        }

        List<PropertyOfDay> propertiesOfDay = netexDayType.getProperties() == null ?
                List.of() : CollectionUtils.emptyIfNull(netexDayType.getProperties().getPropertyOfDay()).stream().toList();
        for (int i = 0; i < propertiesOfDay.size(); i++) {
            List<org.rutebanken.tiamat.model.DayOfWeekEnumeration> daysOfWeek = CollectionUtils.emptyIfNull(propertiesOfDay.get(i).getDaysOfWeek()).stream()
                    .map(dayOfWeek -> org.rutebanken.tiamat.model.DayOfWeekEnumeration.fromValue(dayOfWeek.value()))
                    .distinct()
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            List<org.rutebanken.tiamat.model.HolidayTypeEnumeration> holidayTypes = CollectionUtils.emptyIfNull(propertiesOfDay.get(i).getHolidayTypes()).stream()
                    .map(holidayType -> org.rutebanken.tiamat.model.HolidayTypeEnumeration.fromValue(holidayType.value()))
                    .distinct()
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            if (i == 0) {
                tiamatDayType.setDaysOfWeek(daysOfWeek);
                tiamatDayType.setHolidayTypes(holidayTypes);
                tiamatDayType.setFirstPropertyOfDayCriteria(toCriteria(propertiesOfDay.get(i)));
            } else {
                AdditionalPropertyOfDay additionalPropertyOfDay = AdditionalPropertyOfDay.of(daysOfWeek, holidayTypes);
                additionalPropertyOfDay.setCriteria(toCriteria(propertiesOfDay.get(i)));
                tiamatDayType.getAdditionalPropertiesOfDay().add(additionalPropertyOfDay);
            }
        }

        tiamatDayType.setEarliestTime(netexDayType.getEarliestTime());
        tiamatDayType.setDayLength(netexDayType.getDayLength());

        Set<TimeBand> tiamatTimeBands = mapTimeBands(netexDayType.getTimebands());
        if (CollectionUtils.isNotEmpty(tiamatTimeBands)) {
            tiamatDayType.setTimeBand(tiamatTimeBands);
        }
        return tiamatDayType;
    }

    private static Set<TimeBand> mapTimeBands(Timebands_RelStructure timebands) {
        Set<TimeBand> tiamatTimeBands = new HashSet<>();
        if (timebands == null) {
            return tiamatTimeBands;
        }
        for (Object timeBandJaxb : CollectionUtils.emptyIfNull(timebands.getTimebandRefOrTimeband())) {
            if (timeBandJaxb instanceof Timeband_VersionedChildStructure netexTimeband) {
                TimeBand tiamatTimeBand = new TimeBand();
                tiamatTimeBand.setStartTime(netexTimeband.getStartTime());
                tiamatTimeBand.setEndTime(netexTimeband.getEndTime());

                if (netexTimeband.getDayOffset() != null) {
                    tiamatTimeBand.setDayOffset(netexTimeband.getDayOffset().intValue());
                } else if (LocalTime.MIDNIGHT.equals(netexTimeband.getEndTime())) {
                    tiamatTimeBand.setDayOffset(1);
                }
                tiamatTimeBands.add(tiamatTimeBand);
            }
        }
        return tiamatTimeBands;
    }

    @Override
    public void mapBtoA(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking, MappingContext context) {
        super.mapBtoA(tiamatParking, netexParking, context);
        NetexUtils.fillTypeOfKey(netexParking);

        netexParking.setId(toNetexParkingId(tiamatParking));

        // an empty placeEquipments is not valid against the NeTEx xsd
        if (netexParking.getPlaceEquipments() != null &&
                CollectionUtils.isEmpty(netexParking.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment())) {
            netexParking.setPlaceEquipments(null);
        }

        mapPaymentMethodBtoA(tiamatParking, netexParking);
        Map<String, ParkingAreaRefStructure> exportedAreaRefs = exportedAreaRefs(tiamatParking);
        mapVehicleEntrancesMethodBtoA(tiamatParking, netexParking, exportedAreaRefs);
        mapPassengerEntrancesBtoA(tiamatParking, netexParking, exportedAreaRefs);

        if (tiamatParking.getParkingShortName() != null && StringUtils.isNotBlank(tiamatParking.getParkingShortName().getValue())) {
            netexParking.setShortName(new MultilingualString()
                    .withValue(tiamatParking.getParkingShortName().getValue())
                    .withLang(tiamatParking.getParkingShortName().getLang()));
        }

        List<String> currenciesAccepted = CollectionUtils.emptyIfNull(tiamatParking.getCurrenciesAccepted()).stream()
                .filter(StringUtils::isNotBlank)
                .toList();
        if (!currenciesAccepted.isEmpty()) {
            netexParking.withCurrenciesAccepted(currenciesAccepted);
        }

        if (StringUtils.isNotBlank(tiamatParking.getTopographicPlaceRefId())) {
            netexParking.setTopographicPlaceRef(new TopographicPlaceRefStructure()
                    .withRef(tiamatParking.getTopographicPlaceRefId())
                    .withVersionRef("any"));
        }

        // CardsAccepted is an xsd:NMTOKENS (minLength 1) : never call getCardsAccepted() on the NeTEx object
        // when there is nothing to export, otherwise the lazily created empty list is marshalled as <CardsAccepted/>
        List<String> cardsAccepted = CollectionUtils.emptyIfNull(tiamatParking.getCardsAccepted()).stream()
                .filter(StringUtils::isNotBlank)
                .toList();
        if (!cardsAccepted.isEmpty()) {
            netexParking.withCardsAccepted(cardsAccepted);
        }

        if (StringUtils.isNotEmpty(tiamatParking.getParkingTypeRef())) {
            TypeOfParkingRefStructure typeOfParkingRefStructure = new TypeOfParkingRefStructure();
            typeOfParkingRefStructure.withRef(tiamatParking.getParkingTypeRef());
            typeOfParkingRefStructure.withVersion("any");
            netexParking.setTypeOfParkingRef(typeOfParkingRefStructure);
        }

        mapAddress(tiamatParking, netexParking);

        if (tiamatParking.getPaymentByMobile() == null || tiamatParking.getPaymentByMobile().isEmpty()) {
            netexParking.setPaymentByMobile(null);
            mapAppDownloadUrl(tiamatParking, netexParking);
        }
        mapValidityConditions(tiamatParking, netexParking);
        mapValidBetween(tiamatParking, netexParking);

        if (tiamatParking.getUrl() != null) {
            InfoLinkStructure infoLink = new InfoLinkStructure();
            GroupOfEntities_VersionStructure.InfoLinks infoLinks = new GroupOfEntities_VersionStructure.InfoLinks();
            infoLink.setValue(tiamatParking.getUrl());
            infoLinks.getInfoLink().add(infoLink);

            netexParking.setInfoLinks(infoLinks);
            netexParking.setUrl(null);
        }

        if (tiamatParking.getParkingAreas() != null &&
                !tiamatParking.getParkingAreas().isEmpty()) {

            List<ParkingArea_VersionStructure> parkingAreas = new ArrayList<>();
            for (org.rutebanken.tiamat.model.ParkingArea pa : tiamatParking.getParkingAreas()) {
                ParkingArea netexArea = mapperFacade.map(pa, ParkingArea.class);
                if (SpecificParkingAreaUsageEnumeration.CARPOOL.equals(pa.getSpecificParkingAreaUsage())) {
                    parkingAreas.add(NetexUtils.copyParkingArea(netexArea, new VehiclePoolingParkingArea()));
                } else if (SpecificParkingAreaUsageEnumeration.CARSHARE.equals(pa.getSpecificParkingAreaUsage())) {
                    parkingAreas.add(NetexUtils.copyParkingArea(netexArea, new VehicleSharingParkingArea()));
                } else {
                    parkingAreas.add(netexArea);
                }
            }

            if (!parkingAreas.isEmpty()) {
                parkingAreas.forEach(pa -> {
                    SiteRefStructure siteRefStructure = new SiteRefStructure();
                    siteRefStructure.setRef(netexParking.getId());
                    siteRefStructure.setVersion(netexParking.getVersion());
                    pa.setSiteRef(siteRefStructure);
                    pa.getRest().stream()
                            .map(JAXBElement::getValue)
                            .filter(ParkingBays_RelStructure.class::isInstance)
                            .flatMap(bays -> ((ParkingBays_RelStructure) bays).getParkingBayRefOrParkingBay_().stream())
                            .map(JAXBElement::getValue)
                            .filter(ParkingBay.class::isInstance)
                            .forEach(bay -> ((ParkingBay) bay).setSiteRef(new SiteRefStructure()
                                    .withRef(netexParking.getId())
                                    .withVersion(netexParking.getVersion())));
                });
                ParkingAreas_RelStructure parkingAreasRelStructure = new ParkingAreas_RelStructure();
                parkingAreasRelStructure.getParkingAreaRefOrParkingArea_().addAll(parkingAreas.stream()
                        .map(pa -> {
                            if (pa instanceof VehiclePoolingParkingArea vppa) {
                                return netexObjectFactory.createVehiclePoolingParkingArea(vppa);
                            } else if (pa instanceof VehicleSharingParkingArea vspa) {
                                return netexObjectFactory.createVehicleSharingParkingArea(vspa);
                            } else {
                                return netexObjectFactory.createParkingArea((ParkingArea) pa);
                            }
                        })
                        .toList());

                netexParking.setParkingAreas(parkingAreasRelStructure);
            }
        }
    }

    public static String toNetexParkingId(org.rutebanken.tiamat.model.Parking tiamatParking) {
        if (tiamatParking.getNetexId() != null && PARKING_ID_PATTERN.matcher(tiamatParking.getNetexId()).matches()) {
            // netex id already in french NeTEx format (generated by Tiamat)
            return tiamatParking.getNetexId();
        }

        String originalId =
                tiamatParking.getKeyValues().get(ORIGINAL_ID_KEY).getItems().stream().findFirst().orElseThrow();

        if (PARKING_ID_PATTERN.matcher(originalId).matches()) {
            return originalId;
        } else if (PARKING_PAN_ID_PATTERN.matcher(originalId).matches()) {
            return panParkingIdToNetexParkingId(originalId);
        }
        return otherParkingIdToNetexParkingId(originalId, tiamatParking.getInsee());
    }

    private void mapValidityConditions(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking) {

        if (CollectionUtils.isEmpty(tiamatParking.getAvailabilityConditions()) && tiamatParking.getValidityTriggers().isEmpty()) {
            return;
        }

        Map<String, String> exportedConditionIds = new HashMap<>();
        CollectionUtils.emptyIfNull(tiamatParking.getAvailabilityConditions()).stream()
                .filter(condition -> condition.getImportedId() != null && condition.getNetexId() != null)
                .forEach(condition -> exportedConditionIds.put(condition.getImportedId(), condition.getNetexId()));
        List<String> triggerIds = new ArrayList<>();
        for (int i = 0; i < tiamatParking.getValidityTriggers().size(); i++) {
            String triggerId = superId + ":ValidityTrigger:" + (tiamatParking.getId() != null ? tiamatParking.getId() : UUID.randomUUID()) + "-" + (i + 1);
            triggerIds.add(triggerId);
            String importedId = tiamatParking.getValidityTriggers().get(i).getImportedId();
            if (importedId != null) {
                exportedConditionIds.put(importedId, triggerId);
            }
        }

        ValidityConditions_RelStructure validityConditionStruct = new ValidityConditions_RelStructure();
        for (org.rutebanken.tiamat.model.AvailabilityCondition availabilityCondition : CollectionUtils.emptyIfNull(tiamatParking.getAvailabilityConditions())) {
            AvailabilityCondition netexAvailabilityCondition = new AvailabilityCondition();
            netexAvailabilityCondition.setId(availabilityCondition.getNetexId());
            netexAvailabilityCondition.setVersion("any");
            netexAvailabilityCondition.setWithConditionRef(toWithConditionRef(availabilityCondition.getWithConditionRef(),
                    availabilityCondition.getWithConditionRefExternal(), exportedConditionIds));
            if (availabilityCondition.getValidBetween() != null) {
                netexAvailabilityCondition.setFromDate(NetexUtils.toLocalDateTime(availabilityCondition.getValidBetween().getFromDate()));
                netexAvailabilityCondition.setToDate(NetexUtils.toLocalDateTime(availabilityCondition.getValidBetween().getToDate()));
            }
            netexAvailabilityCondition.setIsAvailable(availabilityCondition.isAvailable());

            if (CollectionUtils.isNotEmpty(availabilityCondition.getDayTypes())) {
                DayTypes_RelStructure dayTypeStruct = new DayTypes_RelStructure();
                for (org.rutebanken.tiamat.model.DayType dayType : availabilityCondition.getDayTypes()) {
                    dayTypeStruct.getDayTypeRefOrDayType_().add(netexObjectFactory.createDayType(toNetexDayType(dayType)));
                }
                netexAvailabilityCondition.setDayTypes(dayTypeStruct);
            }

            netexAvailabilityCondition.setTimebands(toNetexTimebands(availabilityCondition.getTimeBands()));
            netexAvailabilityCondition.setOperatingDays(toNetexOperatingDays(availabilityCondition));

            validityConditionStruct.getValidityConditionRefOrValidBetweenOrValidityCondition_()
                    .add(netexObjectFactory.createAvailabilityCondition(netexAvailabilityCondition));
        }

        for (int i = 0; i < tiamatParking.getValidityTriggers().size(); i++) {
            ValidityTriggerValue trigger = tiamatParking.getValidityTriggers().get(i);
            ValidityTrigger netexTrigger = new ValidityTrigger()
                    .withId(triggerIds.get(i))
                    .withVersion("any");
            if (trigger.getName() != null) {
                netexTrigger.setName(new MultilingualString().withValue(trigger.getName()));
            }
            if (trigger.getDescription() != null) {
                netexTrigger.setDescription(new MultilingualString().withValue(trigger.getDescription()));
            }
            netexTrigger.setWithConditionRef(toWithConditionRef(trigger.getWithConditionRef(), trigger.getWithConditionRefExternal(), exportedConditionIds));
            if (trigger.getTriggerObjectRef() != null) {
                netexTrigger.setTriggerObjectRef(new VersionOfObjectRefStructure()
                        .withRef(trigger.getTriggerObjectRef())
                        .withNameOfRefClass(trigger.getTriggerObjectRefNameOfClass()));
            }
            if (trigger.getPrivateCode() != null) {
                netexTrigger.setPrivateCode(new PrivateCodeStructure().withValue(trigger.getPrivateCode()));
            }
            validityConditionStruct.getValidityConditionRefOrValidBetweenOrValidityCondition_()
                    .add(netexObjectFactory.createValidityTrigger(netexTrigger));
        }
        netexParking.setValidityConditions(validityConditionStruct);
    }

    private static ValidityConditionRefStructure toWithConditionRef(String withConditionRef, Boolean external, Map<String, String> exportedConditionIds) {
        if (withConditionRef == null) {
            return null;
        }
        if (Boolean.TRUE.equals(external)) {
            return new ValidityConditionRefStructure().withRef(withConditionRef).withVersionRef("any");
        }
        String exportedId = exportedConditionIds.get(withConditionRef);
        return exportedId != null ?
                new ValidityConditionRefStructure().withRef(exportedId).withVersion("any") :
                new ValidityConditionRefStructure().withRef(withConditionRef);
    }

    private static void mapValidBetween(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking) {
        netexParking.getValidBetween().clear();
        org.rutebanken.tiamat.model.ValidBetween validBetween = tiamatParking.getValidBetween();
        if (validBetween == null || (validBetween.getFromDate() == null && validBetween.getToDate() == null)) {
            return;
        }
        if (netexParking.getValidityConditions() == null) {
            netexParking.setValidityConditions(new ValidityConditions_RelStructure());
        }
        netexParking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().addFirst(new ValidBetween()
                .withFromDate(NetexUtils.toLocalDateTime(validBetween.getFromDate()))
                .withToDate(NetexUtils.toLocalDateTime(validBetween.getToDate())));
    }

    private static DayType toNetexDayType(org.rutebanken.tiamat.model.DayType dayType) {
        DayType netexDayType = new DayType();
        netexDayType.setId(dayType.getNetexId());
        netexDayType.setVersion("any");
        if (dayType.getName() != null && StringUtils.isNotBlank(dayType.getName().getValue())) {
            netexDayType.setName(new MultilingualString().withValue(dayType.getName().getValue()).withLang(dayType.getName().getLang()));
        }
        if (dayType.getDescription() != null && StringUtils.isNotBlank(dayType.getDescription().getValue())) {
            netexDayType.setDescription(new MultilingualString().withValue(dayType.getDescription().getValue()).withLang(dayType.getDescription().getLang()));
        }

        PropertiesOfDay_RelStructure propOfDayStruct = new PropertiesOfDay_RelStructure();
        if (CollectionUtils.isNotEmpty(dayType.getDaysOfWeek()) || CollectionUtils.isNotEmpty(dayType.getHolidayTypes())
                || dayType.getFirstPropertyOfDayCriteria() != null || !dayType.getAdditionalPropertiesOfDay().isEmpty()) {
            propOfDayStruct.getPropertyOfDay().add(toNetexPropertyOfDay(dayType.getDaysOfWeek(), dayType.getHolidayTypes(), dayType.getFirstPropertyOfDayCriteria()));
        }
        for (AdditionalPropertyOfDay additionalPropertyOfDay : dayType.getAdditionalPropertiesOfDay()) {
            propOfDayStruct.getPropertyOfDay().add(toNetexPropertyOfDay(additionalPropertyOfDay.daysOfWeekList(),
                    additionalPropertyOfDay.holidayTypesList(), additionalPropertyOfDay.getCriteria()));
        }
        if (!propOfDayStruct.getPropertyOfDay().isEmpty()) {
            netexDayType.setProperties(propOfDayStruct);
        }

        netexDayType.setEarliestTime(dayType.getEarliestTime());
        netexDayType.setDayLength(dayType.getDayLength());
        netexDayType.setTimebands(toNetexTimebands(dayType.getTimeBand()));
        return netexDayType;
    }

    private static PropertyOfDay toNetexPropertyOfDay(List<org.rutebanken.tiamat.model.DayOfWeekEnumeration> daysOfWeek,
                                                      List<org.rutebanken.tiamat.model.HolidayTypeEnumeration> holidayTypes,
                                                      PropertyOfDayCriteria criteria) {
        PropertyOfDay propOfDay = new PropertyOfDay();
        fillNetexPropertyOfDay(propOfDay, criteria);
        CollectionUtils.emptyIfNull(daysOfWeek).forEach(dayOfWeek -> propOfDay.getDaysOfWeek().add(DayOfWeekEnumeration.fromValue(dayOfWeek.value())));
        CollectionUtils.emptyIfNull(holidayTypes).forEach(holidayType -> propOfDay.getHolidayTypes().add(HolidayTypeEnumeration.fromValue(holidayType.value())));
        return propOfDay;
    }

    private static OperatingDays_RelStructure toNetexOperatingDays(org.rutebanken.tiamat.model.AvailabilityCondition availabilityCondition) {
        if (availabilityCondition.getOperatingDays().isEmpty()) {
            return null;
        }
        String idPrefix = StringUtils.replace(availabilityCondition.getNetexId(), ":AvailabilityCondition:", ":OperatingDay:");
        OperatingDays_RelStructure operatingDays = new OperatingDays_RelStructure();
        for (int i = 0; i < availabilityCondition.getOperatingDays().size(); i++) {
            OperatingDayValue operatingDayValue = availabilityCondition.getOperatingDays().get(i);
            OperatingDay operatingDay = new OperatingDay()
                    .withId(idPrefix + "-" + (i + 1))
                    .withVersion("any")
                    .withCalendarDate(operatingDayValue.getCalendarDate())
                    .withEarliestTime(operatingDayValue.getEarliestTime())
                    .withDayLength(operatingDayValue.getDayLength());
            if (operatingDayValue.getName() != null) {
                operatingDay.setName(new MultilingualString().withValue(operatingDayValue.getName()));
            }
            operatingDays.getOperatingDayRefOrOperatingDay().add(operatingDay);
        }
        return operatingDays;
    }

    private static Timebands_RelStructure toNetexTimebands(Set<TimeBand> timeBands) {
        if (CollectionUtils.isEmpty(timeBands)) {
            return null;
        }
        Timebands_RelStructure timebandStruct = new Timebands_RelStructure();
        timeBands.stream()
                .sorted(Comparator.comparing(TimeBand::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(timeBand -> {
                    Timeband_VersionedChildStructure netexTimeBand = new Timeband_VersionedChildStructure();
                    netexTimeBand.setId(timeBand.getNetexId());
                    netexTimeBand.setVersion("any");
                    netexTimeBand.setStartTime(timeBand.getStartTime());
                    netexTimeBand.setEndTime(timeBand.getEndTime());
                    if (timeBand.getDayOffset() != null) {
                        netexTimeBand.setDayOffset(BigInteger.valueOf(timeBand.getDayOffset()));
                    }
                    timebandStruct.getTimebandRefOrTimeband().add(netexTimeBand);
                });
        return timebandStruct;
    }

    private static void mapVehicleEntrancesMethodAtoB(Parking netexParking, org.rutebanken.tiamat.model.Parking tiamatParking) {
        if (netexParking.getVehicleEntrances() != null &&
                CollectionUtils.isNotEmpty(netexParking.getVehicleEntrances().getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles())) {

            List<ParkingEntrance> tiamatEntrances = new ArrayList<>();

            for (Object entranceObj : netexParking.getVehicleEntrances().getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles()) {
                // Le contenu peut être un JAXBElement ou l'objet directement selon le unmarshaller
                Object entrance = entranceObj instanceof JAXBElement<?> jaxb ? jaxb.getValue() : entranceObj;
                if (entrance instanceof ParkingEntranceForVehicles netexEntrance) {
                    tiamatEntrances.add(toTiamatEntrance(netexEntrance, netexEntrance.getAreas()));
                }
            }
            tiamatParking.setVehicleEntrances(tiamatEntrances);
        }
    }

    private static void mapPassengerEntrancesAtoB(Parking netexParking, org.rutebanken.tiamat.model.Parking tiamatParking) {
        if (netexParking.getEntrances() == null || CollectionUtils.isEmpty(netexParking.getEntrances().getEntranceRefOrEntrance())) {
            return;
        }
        List<ParkingEntrance> passengerEntrances = new ArrayList<>();
        for (JAXBElement<?> jaxb : netexParking.getEntrances().getEntranceRefOrEntrance()) {
            if (jaxb.getValue() instanceof ParkingPassengerEntrance netexEntrance) {
                passengerEntrances.add(toTiamatEntrance(netexEntrance, netexEntrance.getAreas()));
            } else if (jaxb.getValue() instanceof ParkingEntranceForVehicles netexEntrance) {
                tiamatParking.getVehicleEntrances().add(toTiamatEntrance(netexEntrance, netexEntrance.getAreas()));
            }
        }
        tiamatParking.setPassengerEntrances(passengerEntrances);
    }

    private static ParkingEntrance toTiamatEntrance(SiteEntrance_VersionStructure netexEntrance, ParkingAreaRefs_RelStructure areas) {
        ParkingEntrance tiamatEnt = new ParkingEntrance();
        tiamatEnt.setNetexId(netexEntrance.getId());

        if (netexEntrance.getName() != null) {
            tiamatEnt.setName(new EmbeddableMultilingualString(netexEntrance.getName().getValue(), netexEntrance.getName().getLang()));
        }
        if (netexEntrance.getDescription() != null) {
            tiamatEnt.setDescription(new EmbeddableMultilingualString(netexEntrance.getDescription().getValue(), netexEntrance.getDescription().getLang()));
        }

        if (netexEntrance.getCentroid() != null && netexEntrance.getCentroid().getLocation() != null) {
            LocationStructure structure = netexEntrance.getCentroid().getLocation();
            tiamatEnt.setLongitude(structure.getLongitude());
            tiamatEnt.setLatitude(structure.getLatitude());
        }

        tiamatEnt.setEntrancePublicCode(netexEntrance.getPublicCode());
        if (netexEntrance.getEntranceType() != null) {
            tiamatEnt.setEntranceKind(org.rutebanken.tiamat.model.EntranceEnumeration.fromValue(netexEntrance.getEntranceType().value()));
        }
        tiamatEnt.setExternal(netexEntrance.isIsExternal());
        tiamatEnt.setEntry(netexEntrance.isIsEntry());
        tiamatEnt.setExit(netexEntrance.isIsExit());
        tiamatEnt.setEntranceWidth(netexEntrance.getWidth());
        tiamatEnt.setEntranceHeight(netexEntrance.getHeight());
        if (netexEntrance.getGated() != null) {
            tiamatEnt.setGated(org.rutebanken.tiamat.model.GatedEnumeration.fromValue(netexEntrance.getGated().value()));
        }
        if (netexEntrance.getLighting() != null) {
            tiamatEnt.setLighting(org.rutebanken.tiamat.model.LightingEnumeration.fromValue(netexEntrance.getLighting().value()));
        }

        if (areas != null) {
            areas.getParkingAreaRef().stream()
                    .map(JAXBElement::getValue)
                    .map(VersionOfObjectRefStructure::getRef)
                    .filter(StringUtils::isNotBlank)
                    .findFirst()
                    .ifPresent(tiamatEnt::setAreaRef);
        }
        return tiamatEnt;
    }

    private void mapVehicleEntrancesMethodBtoA(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking,
                                               Map<String, ParkingAreaRefStructure> exportedAreaRefs) {
        if (CollectionUtils.isEmpty(tiamatParking.getVehicleEntrances())) {
            return;
        }

        ParkingEntrancesForVehicles_RelStructure entrancesRel = new ParkingEntrancesForVehicles_RelStructure();

        for (ParkingEntrance tiamatEnt : tiamatParking.getVehicleEntrances()) {
            ParkingEntranceForVehicles netexEnt = new ParkingEntranceForVehicles();
            fillNetexEntrance(tiamatEnt, netexEnt, netexParking);
            netexEnt.setAreas(toAreaRefs(tiamatEnt, exportedAreaRefs));
            entrancesRel.getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles().add(netexEnt);
        }

        netexParking.setVehicleEntrances(entrancesRel);
    }

    private void mapPassengerEntrancesBtoA(org.rutebanken.tiamat.model.Parking tiamatParking, Parking netexParking,
                                           Map<String, ParkingAreaRefStructure> exportedAreaRefs) {
        if (CollectionUtils.isEmpty(tiamatParking.getPassengerEntrances())) {
            return;
        }

        SiteEntrances_RelStructure entrancesRel = new SiteEntrances_RelStructure();
        for (ParkingEntrance tiamatEnt : tiamatParking.getPassengerEntrances()) {
            ParkingPassengerEntrance netexEnt = new ParkingPassengerEntrance();
            fillNetexEntrance(tiamatEnt, netexEnt, netexParking);
            netexEnt.setAreas(toAreaRefs(tiamatEnt, exportedAreaRefs));
            entrancesRel.getEntranceRefOrEntrance().add(netexObjectFactory.createParkingPassengerEntrance(netexEnt));
        }
        netexParking.setEntrances(entrancesRel);
    }

    private static void fillNetexEntrance(ParkingEntrance tiamatEnt, SiteEntrance_VersionStructure netexEnt, Parking netexParking) {
        netexEnt.setId(tiamatEnt.getNetexId());
        netexEnt.setVersion(String.valueOf(tiamatEnt.getVersion()));

        if (tiamatEnt.getName() != null && StringUtils.isNotBlank(tiamatEnt.getName().getValue())) {
            netexEnt.setName(new MultilingualString().withValue(tiamatEnt.getName().getValue()).withLang(tiamatEnt.getName().getLang()));
        }
        if (tiamatEnt.getDescription() != null && StringUtils.isNotBlank(tiamatEnt.getDescription().getValue())) {
            netexEnt.setDescription(new MultilingualString().withValue(tiamatEnt.getDescription().getValue()).withLang(tiamatEnt.getDescription().getLang()));
        }

        if (tiamatEnt.getLongitude() != null && tiamatEnt.getLatitude() != null) {
            LocationStructure location = new LocationStructure();
            location.setLongitude(tiamatEnt.getLongitude());
            location.setLatitude(tiamatEnt.getLatitude());

            SimplePoint_VersionStructure centroid = new SimplePoint_VersionStructure();
            centroid.setLocation(location);
            netexEnt.setCentroid(centroid);
        }

        SiteRefStructure siteRef = new SiteRefStructure();
        siteRef.setRef(netexParking.getId());
        siteRef.setVersion(netexParking.getVersion());
        netexEnt.setSiteRef(siteRef);

        netexEnt.setPublicCode(tiamatEnt.getEntrancePublicCode());
        if (tiamatEnt.getEntranceKind() != null) {
            netexEnt.setEntranceType(EntranceEnumeration.fromValue(tiamatEnt.getEntranceKind().value()));
        }
        netexEnt.setIsExternal(tiamatEnt.getExternal());
        netexEnt.setIsEntry(tiamatEnt.getEntry());
        netexEnt.setIsExit(tiamatEnt.getExit());
        netexEnt.setWidth(tiamatEnt.getEntranceWidth());
        netexEnt.setHeight(tiamatEnt.getEntranceHeight());
        if (tiamatEnt.getGated() != null) {
            netexEnt.setGated(GatedEnumeration.fromValue(tiamatEnt.getGated().value()));
        }
        if (tiamatEnt.getLighting() != null) {
            netexEnt.setLighting(LightingEnumeration.fromValue(tiamatEnt.getLighting().value()));
        }
    }

    private static ParkingAreaRefs_RelStructure toAreaRefs(ParkingEntrance tiamatEnt, Map<String, ParkingAreaRefStructure> exportedAreaRefs) {
        if (StringUtils.isBlank(tiamatEnt.getAreaRef())) {
            return null;
        }
        ParkingAreaRefStructure areaRef = exportedAreaRefs.getOrDefault(tiamatEnt.getAreaRef(),
                new ParkingAreaRefStructure().withRef(tiamatEnt.getAreaRef()));
        ParkingAreaRefs_RelStructure areas = new ParkingAreaRefs_RelStructure();
        areas.getParkingAreaRef().add(netexObjectFactory.createParkingAreaRef(
                new ParkingAreaRefStructure().withRef(areaRef.getRef()).withVersion(areaRef.getVersion())));
        return areas;
    }

    private static Map<String, ParkingAreaRefStructure> exportedAreaRefs(org.rutebanken.tiamat.model.Parking tiamatParking) {
        Map<String, ParkingAreaRefStructure> exportedAreaRefs = new HashMap<>();
        for (org.rutebanken.tiamat.model.ParkingArea area : CollectionUtils.emptyIfNull(tiamatParking.getParkingAreas())) {
            if (area.getNetexId() == null) {
                continue;
            }
            ParkingAreaRefStructure exportedRef = new ParkingAreaRefStructure()
                    .withRef(StringUtils.appendIfMissing(area.getNetexId(), ":LOC"))
                    .withVersion(String.valueOf(area.getVersion()));
            exportedAreaRefs.put(area.getNetexId(), exportedRef);
            area.getOriginalIds().forEach(originalId -> exportedAreaRefs.put(originalId, exportedRef));
        }
        return exportedAreaRefs;
    }


    private static void mapCentroidFromFirstVehicleEntranceMethodAtoB(Parking netexParking,
                                                            org.rutebanken.tiamat.model.Parking tiamatParking) {
        if (netexParking == null || netexParking.getVehicleEntrances() == null) {
            return;
        }

        List<Object> entrances = netexParking.getVehicleEntrances()
                .getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles();
        if (entrances == null || entrances.isEmpty()) {
            return;
        }

        Object firstObj = entrances.getFirst();
        ParkingEntranceForVehicles firstEntrance = null;

        if (firstObj instanceof JAXBElement<?>) {
            firstEntrance = (ParkingEntranceForVehicles) ((JAXBElement<?>) firstObj).getValue();
        } else if (firstObj instanceof ParkingEntranceForVehicles) {
            firstEntrance = (ParkingEntranceForVehicles) firstObj;
        }

        if (firstEntrance != null
                && firstEntrance.getCentroid() != null
                && firstEntrance.getCentroid().getLocation() != null) {

            LocationStructure loc = firstEntrance.getCentroid().getLocation();
            if (loc.getLongitude() != null && loc.getLatitude() != null) {
                tiamatParking.setCentroid(ImporterUtils.createPoint(loc.getLongitude().doubleValue(), loc.getLatitude().doubleValue()));
            }
        }
    }
}
