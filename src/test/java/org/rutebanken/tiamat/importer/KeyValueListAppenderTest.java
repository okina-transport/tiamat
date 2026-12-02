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

import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.model.StopPlace;
import org.rutebanken.tiamat.model.Value;
import org.springframework.test.annotation.DirtiesContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.EXTERNAL_REF;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.ORIGINAL_ID_KEY;
//test update
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class KeyValueListAppenderTest {
    
    @Test
    void twoValuesMustNotBeAddedTwice() {
        StopPlace newStopPlace = new StopPlace();
        newStopPlace.getKeyValues().put("key", new Value("value"));

        StopPlace existingStopPlace = new StopPlace();
        existingStopPlace.getKeyValues().put("key", new Value("value"));

        boolean changed = new KeyValueListAppender().appendToOriginalId("key", newStopPlace, existingStopPlace);
        assertThat(changed).isFalse();
        assertThat(existingStopPlace.getKeyValues().get("key").getItems()).hasSize(1);
    }


    @Test
    void addNewValues() {
        StopPlace newStopPlace = new StopPlace();
        newStopPlace.getKeyValues().put("key", new Value("newValue"));

        StopPlace existingStopPlace = new StopPlace();
        existingStopPlace.getKeyValues().put("key", new Value("oldValue"));

        boolean changed = new KeyValueListAppender().appendToOriginalId("key", newStopPlace, existingStopPlace);
        assertThat(changed).isTrue();
        assertThat(existingStopPlace.getKeyValues().get("key").getItems()).hasSize(2);
    }

    @Test
    void externalRefIsSetWhenMissing() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", null);

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isTrue();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDEP");
    }

    @Test
    void externalRefUnchangedIsNotAChange() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isFalse();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDEP");
    }

    @Test
    void externalRefIsReplacedWhenTheSingleSourceChangesIt() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "NEW_REF");
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isTrue();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("NEW_REF");
    }

    @Test
    void externalRefIsKeptWhenTheObjectHasSeveralSources() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDES", "BMONDES");
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");
        existing.getOriginalIds().add("BORDEAUX_METROPOLE:StopPlace:BMONDES");

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isFalse();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDEP");
    }

    @Test
    void externalRefIsSetWhenMissingOnAnObjectWithSeveralSources() {
        StopPlace incoming = stopPlace("SNCF_GRANDES_LIGNES:StopPlace:OCE87611137", "OCE87611137");
        StopPlace existing = stopPlace("SNCF:StopPlace:OCE87611137_OKINA_train", null);
        existing.getOriginalIds().add("SNCF_GRANDES_LIGNES:StopPlace:OCE87611137");

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isTrue();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("OCE87611137");
    }

    @Test
    void legacySeveralExternalRefsAreNormalizedOnce() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDES", "BMONDES");
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");
        existing.getOriginalIds().add("BORDEAUX_METROPOLE:StopPlace:BMONDES");
        existing.getOrCreateValues(EXTERNAL_REF).add("BMONDES");
        KeyValueListAppender appender = new KeyValueListAppender();

        boolean firstImportChanged = appender.appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);
        boolean secondImportChanged = appender.appendKeyValueExternalRef(EXTERNAL_REF,
                stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP"), existing);

        assertThat(firstImportChanged).isTrue();
        assertThat(secondImportChanged).isFalse();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDES");
    }

    @Test
    void externalRefWithoutIncomingValueIsKept() {
        StopPlace incoming = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", null);
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");

        boolean changed = new KeyValueListAppender().appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing);

        assertThat(changed).isFalse();
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDEP");
    }

    /**
     * Prod case (MOBIITI:StopPlace:45448): three stations of the producer are merged in a single stop place. They
     * are imported one after the other, like TransactionalMatchingAppendingStopPlaceImporter does (imported-ids
     * appended first, then the external-ref). Re-importing the same file must not change the stop place anymore.
     */
    @Test
    void reimportingMergedStationsDoesNotMakeTheExternalRefAlternate() {
        KeyValueListAppender appender = new KeyValueListAppender();
        StopPlace existing = stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP");
        List<StopPlace> incomingStations = List.of(
                stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDEP", "BMONDEP"),
                stopPlace("BORDEAUX_METROPOLE:StopPlace:BMONDES", "BMONDES"),
                stopPlace("BORDEAUX_METROPOLE:StopPlace:BPMONDE", "BPMONDE"));

        // first import: the stations are merged, the imported-ids are added
        importStations(appender, incomingStations, existing);

        // following imports of the same file: nothing changes
        for (int i = 0; i < 3; i++) {
            assertThat(importStations(appender, incomingStations, existing)).isZero();
        }
        assertThat(existing.getOrCreateValues(EXTERNAL_REF)).containsExactly("BMONDEP");
        assertThat(existing.getOriginalIds()).hasSize(3);
    }

    /**
     * @return the number of incoming stations which changed the existing stop place (i.e. new versions)
     */
    private static int importStations(KeyValueListAppender appender, List<StopPlace> incomingStations, StopPlace existing) {
        int changes = 0;
        for (StopPlace incoming : incomingStations) {
            boolean changed = appender.appendToOriginalId(ORIGINAL_ID_KEY, incoming, existing);
            if (appender.appendKeyValueExternalRef(EXTERNAL_REF, incoming, existing)) {
                changed = true;
            }
            if (changed) {
                changes++;
            }
        }
        return changes;
    }

    private static StopPlace stopPlace(String importedId, String externalRef) {
        StopPlace stopPlace = new StopPlace();
        stopPlace.getOriginalIds().add(importedId);
        if (externalRef != null) {
            stopPlace.getOrCreateValues(EXTERNAL_REF).add(externalRef);
        }
        return stopPlace;
    }

    @Test
    void keepExistingValues() {
        StopPlace newStopPlace = new StopPlace();

        StopPlace existingStopPlace = new StopPlace();
        existingStopPlace.getKeyValues().put("key", new Value("oldValue"));

        boolean changed = new KeyValueListAppender().appendToOriginalId("key", newStopPlace, existingStopPlace);
        assertThat(changed).isFalse();
        assertThat(existingStopPlace.getKeyValues().get("key").getItems()).hasSize(1);
    }
}