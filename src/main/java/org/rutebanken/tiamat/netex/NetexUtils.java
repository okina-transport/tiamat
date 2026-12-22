package org.rutebanken.tiamat.netex;

import jakarta.xml.bind.JAXBElement;
import org.rutebanken.netex.model.*;
import org.rutebanken.tiamat.netex.mapping.PublicationDeliveryHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.rutebanken.tiamat.importer.NetexImporter.IMPORT_CORRELATION_ID;
import static org.rutebanken.tiamat.netex.mapping.NetexMappingContextThreadLocal.updateMappingGeneralFrameContext;

public class NetexUtils {

    private static final Logger logger = LoggerFactory.getLogger(NetexUtils.class);

    public static List<Quay> getQuaysFromStopPlace(StopPlace stopPlace){
        List<Quay> quays = new ArrayList<>();
        List<Object> rawQuayList = stopPlace.getQuays().getQuayRefOrQuay().stream().map(JAXBElement::getValue).collect(Collectors.toList());
        if (!rawQuayList.isEmpty()){
            quays = rawQuayList.stream()
                                .map(quayObj -> (Quay) quayObj)
                                .collect(Collectors.toList());

        }
        return quays;
    }

    public static boolean isEmptyPlaceEquipments(PlaceEquipments_RelStructure placeEquipments) {
        return placeEquipments != null
                && (placeEquipments.getInstalledEquipmentRefOrInstalledEquipment() == null
                || placeEquipments.getInstalledEquipmentRefOrInstalledEquipment().isEmpty());
    }


    public static BigInteger getParkingAreaTotalCapacity(List<JAXBElement<?>> rest) {
        if (rest == null) {
            return null;
        }
        return rest.stream()
                .filter(element -> "TotalCapacity".equals(element.getName().getLocalPart()))
                .map(element -> (BigInteger) element.getValue())
                .findFirst()
                .orElse(null);
    }

    public static void fillTypeOfKey(DataManagedObjectStructure object){
        if (object.getKeyList() == null || object.getKeyList().getKeyValue() == null || object.getKeyList().getKeyValue().isEmpty()){
            return;
        }

        for (KeyValueStructure keyValueStructure : object.getKeyList().getKeyValue()) {
            if ("imported-id".equals(keyValueStructure.getKey()) || "external-ref".equals(keyValueStructure.getKey())){
                keyValueStructure.setTypeOfKey("ALTERNATE_IDENTIFIER");
            }
        }
    }

    public static <T extends Common_VersionFrameStructure> List<T> getFrames(Class<T> frameClass, PublicationDeliveryStructure publicationDelivery) {
        if (publicationDelivery.getDataObjects() == null) {
            return List.of();
        }
        List<T> frames = new ArrayList<>();
        for (JAXBElement<? extends Common_VersionFrameStructure> frame : publicationDelivery.getDataObjects().getCompositeFrameOrCommonFrame()) {
            if (frameClass.isInstance(frame.getValue())) {
                frames.add(frameClass.cast(frame.getValue()));
            } else if (frame.getValue() instanceof CompositeFrame compositeFrame && compositeFrame.getFrames() != null) {
                compositeFrame.getFrames().getCommonFrame().stream()
                        .map(JAXBElement::getValue)
                        .filter(frameClass::isInstance)
                        .map(frameClass::cast)
                        .forEach(frames::add);
            }
        }
        return frames;
    }

    public static <Parking> List<Parking> getMembers(Class<Parking> clazz, List<JAXBElement<? extends EntityStructure>> members) {
        List<Parking> foundMembers = new ArrayList<>();

        for (JAXBElement<? extends EntityStructure> member : members) {
            if (member.getValue().getClass().equals(clazz)) {
                foundMembers.add(clazz.cast(member.getValue()));
            }
        }

        return foundMembers;
    }

    public static List<JAXBElement<? extends EntityStructure>> getMembersFromPublicationDelivery(PublicationDeliveryStructure publicationDeliveryStructure) {

        PublicationDeliveryHelper publicationDeliveryHelper = new PublicationDeliveryHelper();

        GeneralFrame netexGeneralFrame = publicationDeliveryHelper.findGeneralFrame(publicationDeliveryStructure);
        String requestId = netexGeneralFrame.getId();
        updateMappingGeneralFrameContext(netexGeneralFrame);

        GeneralFrame responseGeneralFrame = new GeneralFrame();
        MDC.put(IMPORT_CORRELATION_ID, requestId);
        logger.info("Publication delivery contains site frame created at {}", netexGeneralFrame.getCreated());
        responseGeneralFrame.withId(requestId + "-response").withVersion("1");

        List<GeneralFrame> generalFrames = getFrames(GeneralFrame.class, publicationDeliveryStructure);
        if (generalFrames.size() > 1 && generalFrames.stream().anyMatch(NetexUtils::containsParking)) {
            return getGeneralFrameMembers(publicationDeliveryStructure);
        }

        if (netexGeneralFrame.getMembers() != null) {
            return netexGeneralFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity();
        }
        return List.of();
    }

    /**
     * @return the members of all the general frames, at the top level of the file or in a composite frame
     */
    public static List<JAXBElement<? extends EntityStructure>> getGeneralFrameMembers(PublicationDeliveryStructure publicationDelivery) {
        return getFrames(GeneralFrame.class, publicationDelivery).stream()
                .filter(generalFrame -> generalFrame.getMembers() != null)
                .flatMap(generalFrame -> generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().stream())
                .collect(Collectors.toList());
    }

    // French profile: the conditions shared by the parkings are in the NETEX_COMMUN frame and the parkings only refer to them
    public static void inlineReferencedAvailabilityConditions(PublicationDeliveryStructure publicationDelivery) {
        List<JAXBElement<? extends EntityStructure>> members = getGeneralFrameMembers(publicationDelivery);
        Map<String, AvailabilityCondition> conditions = getMembers(AvailabilityCondition.class, members).stream()
                .collect(Collectors.toMap(AvailabilityCondition::getId, Function.identity(), (first, second) -> first));
        if (conditions.isEmpty()) {
            return;
        }
        ObjectFactory objectFactory = new ObjectFactory();
        getMembers(Parking.class, members).stream()
                .filter(parking -> parking.getValidityConditions() != null)
                .forEach(parking -> parking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_()
                        .replaceAll(condition -> condition instanceof JAXBElement<?> jaxb
                                && jaxb.getValue() instanceof ValidityConditionRefStructure ref
                                && conditions.containsKey(ref.getRef())
                                ? objectFactory.createAvailabilityCondition(conditions.get(ref.getRef())) : condition));
    }

    private static boolean containsParking(GeneralFrame generalFrame) {
        return generalFrame.getMembers() != null && generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity().stream()
                .anyMatch(member -> member.getValue() instanceof Parking);
    }

    public static <T> List<T> getMembersInstanceOf(Class<T> clazz, List<JAXBElement<? extends EntityStructure>> members) {
        return members.stream()
                .map(JAXBElement::getValue)
                .filter(clazz::isInstance)
                .map(clazz::cast)
                .collect(Collectors.toList());
    }

    public static final ZoneId FRENCH_PROFILE_ZONE_ID = ZoneId.of("Europe/Paris");

    public static Instant toInstant(LocalDateTime localDateTime) {
        return localDateTime == null ? null : localDateTime.atZone(FRENCH_PROFILE_ZONE_ID).toInstant();
    }

    public static LocalDateTime toLocalDateTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, FRENCH_PROFILE_ZONE_ID);
    }

    public static <T extends ParkingArea_VersionStructure> T copyParkingArea(ParkingArea_VersionStructure source, T target) {
        Class<?> clazz = ParkingArea_VersionStructure.class;
        while (clazz != null && clazz != Object.class) {
            for (Field field : clazz.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    field.set(target, field.get(source));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Impossible de copier le champ " + field.getName() + " de la ParkingArea " + source.getId(), e);
                }
            }
            clazz = clazz.getSuperclass();
        }
        return target;
    }
}
