package org.rutebanken.tiamat.importer.merging;

import jakarta.persistence.Transient;
import org.apache.commons.collections4.CollectionUtils;
import org.rutebanken.tiamat.importer.KeyValueListAppender;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.versioning.save.AccessibilityVersionedSaverService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ReflectionUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Component
@Qualifier("mergingUtils")
@Transactional
public class MergingUtils {

    private static final Logger logger = LoggerFactory.getLogger(MergingUtils.class);

    private final KeyValueListAppender keyValueListAppender;
    private final AccessibilityVersionedSaverService accessibilityVersionedSaverService;


    public MergingUtils(KeyValueListAppender keyValueListAppender, AccessibilityVersionedSaverService accessibilityVersionedSaverService) {
        this.keyValueListAppender = keyValueListAppender;
        this.accessibilityVersionedSaverService = accessibilityVersionedSaverService;
    }

    <T> boolean updateProperty(T existingValue, T incomingValue, Consumer<T> setter, String currentField, String netexId) {
        if (((existingValue == null && incomingValue != null) || (existingValue != null && incomingValue != null)) && !Objects.equals(existingValue, incomingValue)) {
            setter.accept(incomingValue);
            logger.info("Updated {} for {}", currentField, netexId);
            return true;
        }
        return false;
    }

    public boolean updateKeyValues(DataManagedObjectStructure existing, DataManagedObjectStructure incoming, String netexId) {
        if (((existing.getKeyValues() == null && incoming.getKeyValues() != null) ||
                (existing.getKeyValues() != null && incoming.getKeyValues() != null)) &&
                        !existing.getKeyValues().equals(incoming.getKeyValues())) {

            // Suppression des clés qui ne sont plus présentes dans incoming
            Iterator<Map.Entry<String, Value>> iterator = existing.getKeyValues().entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, Value> entry = iterator.next();
                if (!incoming.getKeyValues().containsKey(entry.getKey())) {
                    iterator.remove();
                    logger.info("Removed key value for {}", netexId);
                }
            }

            // Ajout/Mise à jour des nouvelles clés-valeurs
            for (Map.Entry<String, Value> entry : incoming.getKeyValues().entrySet()) {
                keyValueListAppender.appendKeyValue(entry.getKey(), incoming, existing);
            }
            logger.info("Updated key values for {}", netexId);
            return true;
        }
        return false;
    }
    
    public boolean updateAccessibilityAccessment(SiteElement existing, SiteElement incoming, String netexId) {
        List<AccessibilityLimitation> accessibilityLimitations = new ArrayList<>();

        if ((existing.getAccessibilityAssessment() == null && incoming.getAccessibilityAssessment() != null) ||
                (existing.getAccessibilityAssessment() != null && incoming.getAccessibilityAssessment() != null &&
                        !existing.getAccessibilityAssessment().equals(incoming.getAccessibilityAssessment()))) {
            if ((existing instanceof StopPlace && incoming instanceof StopPlace) || (existing instanceof Quay && incoming instanceof Quay)) {
                existing.setAccessibilityAssessment(accessibilityVersionedSaverService.saveNewVersionAssessment(incoming.getAccessibilityAssessment(), true));
            } else {
                existing.setAccessibilityAssessment(accessibilityVersionedSaverService.saveNewVersionAssessment(incoming.getAccessibilityAssessment(), false));
            }

            logger.info("Updated accessibility assessment for {}", netexId);

            if (!existing.getAccessibilityAssessment().getLimitations().equals(incoming.getAccessibilityAssessment().getLimitations())) {
                existing.getAccessibilityAssessment().getLimitations().clear();
                for (AccessibilityLimitation limitation : incoming.getAccessibilityAssessment().getLimitations()) {
                    if ((existing instanceof StopPlace && incoming instanceof StopPlace) || (existing instanceof Quay && incoming instanceof Quay)) {
                        accessibilityLimitations.add(accessibilityVersionedSaverService.saveNewVersionLimitation(limitation, true));
                    } else {
                        accessibilityLimitations.add(accessibilityVersionedSaverService.saveNewVersionLimitation(limitation, false));
                    }
                }
                existing.getAccessibilityAssessment().getLimitations().addAll(accessibilityLimitations);
                logger.info("Updated accessibility limitations for {}", netexId);
            }
            return true;
        }
        return false;
    }

    public static Set<String> availabilityConditionsSignature(Set<AvailabilityCondition> availabilityConditions) {
        return CollectionUtils.emptyIfNull(availabilityConditions).stream()
                .map(availabilityCondition -> availabilityCondition.isAvailable() + ";" + availabilityCondition.getValidBetween() + ";"
                        + availabilityCondition.getImportedId() + ";" + availabilityCondition.getWithConditionRef() + ";"
                        + availabilityCondition.getWithConditionRefExternal() + ";"
                        + timeBandsSignature(availabilityCondition.getTimeBands()) + ";" + availabilityCondition.getOperatingDays() + ";" +
                        CollectionUtils.emptyIfNull(availabilityCondition.getDayTypes()).stream()
                                .map(dayType -> sortedNames(dayType.getDaysOfWeek()) + "/" + sortedNames(dayType.getHolidayTypes())
                                        + "/" + dayType.getFirstPropertyOfDayCriteria()
                                        + dayType.getAdditionalPropertiesOfDay()
                                        + "/" + dayType.getEarliestTime() + "+" + dayType.getDayLength()
                                        + "/" + multilingualValue(dayType.getName()) + "/" + multilingualValue(dayType.getDescription())
                                        + "=" + timeBandsSignature(dayType.getTimeBand()))
                                .sorted()
                                .collect(Collectors.joining("|")))
                .collect(Collectors.toSet());
    }

    /**
     * Compares the stored values of the equipments, without their ids and versions: they are generated again at each import.
     */
    public static boolean haveSameInstalledEquipments(PlaceEquipment first, PlaceEquipment second) {
        return installedEquipmentsSignature(first).equals(installedEquipmentsSignature(second));
    }

    private static List<String> installedEquipmentsSignature(PlaceEquipment placeEquipment) {
        return placeEquipment.getInstalledEquipment().stream().map(MergingUtils::equipmentSignature).sorted().toList();
    }

    private static String equipmentSignature(InstalledEquipment_VersionStructure equipment) {
        StringJoiner signature = new StringJoiner(";", equipment.getClass().getSimpleName() + ";", "");
        ReflectionUtils.doWithFields(equipment.getClass(), field -> {
            field.setAccessible(true);
            Object value = field.get(equipment);
            if (value instanceof BigDecimal decimal) {
                // the scale of a decimal changes once stored
                value = decimal.stripTrailingZeros().toPlainString();
            } else if (value instanceof PrivateCodeStructure privateCode) {
                value = privateCode.getValue() + "/" + privateCode.getType();
            }
            signature.add(field.getName() + "=" + value);
        }, field -> Equipment_VersionStructure.class.isAssignableFrom(field.getDeclaringClass()) && !field.isAnnotationPresent(Transient.class));
        return signature.toString();
    }

    private static String timeBandsSignature(Set<TimeBand> timeBands) {
        return CollectionUtils.emptyIfNull(timeBands).stream()
                .map(timeBand -> timeBand.getStartTime() + "-" + timeBand.getEndTime() + "+" + timeBand.getDayOffset())
                .sorted()
                .collect(Collectors.joining(","));
    }

    private static String multilingualValue(EmbeddableMultilingualString multilingualString) {
        return multilingualString == null ? null : multilingualString.getValue();
    }

    private static String sortedNames(List<? extends Enum<?>> values) {
        return CollectionUtils.emptyIfNull(values).stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }
}
