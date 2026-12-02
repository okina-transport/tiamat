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

package org.rutebanken.tiamat.importer;

import org.rutebanken.tiamat.model.DataManagedObjectStructure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.TreeSet;

@Component
public class KeyValueListAppender {

    private static final Logger logger = LoggerFactory.getLogger(KeyValueListAppender.class);

    public boolean appendToOriginalId(String key, DataManagedObjectStructure newObject, DataManagedObjectStructure existingObject) {

        Set<String> existingObjectIds = existingObject.getOrCreateValues(key);
        Set<String> newObjectIds = newObject.getOrCreateValues(key);

        boolean changed = false;
        for (String newOriginalId : newObjectIds) {
            if (!existingObjectIds.contains(newOriginalId)) {
                logger.debug("Adding new {} '{}' to existing object {}", key, newOriginalId, existingObject);
                existingObjectIds.add(newOriginalId);
                changed = true;
            }
        }
        return changed;
    }


    public boolean appendKeyValue(String key, DataManagedObjectStructure newObject, DataManagedObjectStructure existingObject) {
        Set<String> existingObjectIds = existingObject.getOrCreateValues(key);
        Set<String> newObjectIds = newObject.getOrCreateValues(key);

        boolean changed = false;
        for (String newOriginalId : newObjectIds) {
            if (!existingObjectIds.contains(newOriginalId)) {
                existingObjectIds.clear();
                logger.debug("Adding new {} '{}' to existing object {}", key, newOriginalId, existingObject);
                existingObjectIds.add(newOriginalId);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Updates the single-valued external reference (ex: external-ref) of an existing object from an incoming object.
     * <ul>
     * <li>the existing object has no value: the incoming value is set;</li>
     * <li>the existing object already has the incoming value, and only it: nothing changes;</li>
     * <li>the existing object has several values (legacy data): it is normalized to the incoming value;</li>
     * <li>the existing object has a single source (at most one imported-id): its value is replaced by the incoming
     * one, the producer changed it;</li>
     * <li>the existing object has several sources (several imported-ids: merged stops, or several producers): its
     * value is kept. Each source sends its own value, replacing it would make the value alternate between the
     * sources at each import, creating a new version of the object each time.</li>
     * </ul>
     * The imported-ids of the incoming object must have been appended to the existing object before calling this
     * method, so that a newly merged source is taken into account.
     *
     * @return true when the value of the existing object changed
     */
    public boolean appendKeyValueExternalRef(String key, DataManagedObjectStructure newObject, DataManagedObjectStructure existingObject) {
        Set<String> newValues = newObject.getOrCreateValues(key);
        if (newValues.isEmpty()) {
            return false;
        }
        Set<String> existingValues = existingObject.getOrCreateValues(key);
        if (existingValues.size() == 1 && newValues.containsAll(existingValues)) {
            return false;
        }

        // sorted, so that the value kept is the same at each import when the incoming object has several values
        String newValue = new TreeSet<>(newValues).first();
        boolean singleSource = existingObject.getOriginalIds().size() <= 1;
        if (existingValues.size() == 1 && !singleSource) {
            logger.debug("Keeping {} '{}' of object {} which has several sources, ignoring incoming value '{}'",
                    key, existingValues, existingObject.getNetexId(), newValue);
            return false;
        }

        logger.debug("Replacing {} {} by '{}' on existing object {}", key, existingValues, newValue, existingObject.getNetexId());
        existingValues.clear();
        existingValues.add(newValue);
        return true;
    }
}
