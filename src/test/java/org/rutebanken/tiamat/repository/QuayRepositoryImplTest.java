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

package org.rutebanken.tiamat.repository;

import com.google.common.collect.Sets;

import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.dtoassembling.dto.IdMappingDto;
import org.rutebanken.tiamat.dtoassembling.dto.JbvCodeMappingDto;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.versioning.VersionCreator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.MERGED_ID_KEY;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.ORIGINAL_ID_KEY;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class QuayRepositoryImplTest extends TiamatIntegrationTest {

    @Autowired
    private VersionCreator versionCreator;

    private Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    @Test
    public void findByKeyValue() {

        Quay version1 = new Quay();
        version1.getOrCreateValues("test").add("value");
        version1.setVersion(1L);
        quayRepository.save(version1);

        Quay version2 = versionCreator.createCopy(version1, Quay.class);
        version2.setVersion(2L);

        quayRepository.save(version2);

        quayRepository.flush();

        quayRepository.findFirstByKeyValues("test", Sets.newHashSet("value"));

    }

    @Test
    public void findKeyValueMappingsForQuayReturnsQuayWithParentValidAtPointIntimeForImportedId() {

        String importedIdPosix = "187";
        String importedId = "XXX:Quay:" + importedIdPosix;

        StopPlace childStop = new StopPlace();
        childStop.setVersion(1L);

        Quay quay = new Quay();
        quay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);

        childStop.getQuays().add(quay);

        StopPlace parentStop = new StopPlace();
        parentStop.setParentStopPlace(true);
        parentStop.setVersion(2L);
        parentStop.setValidBetween(new ValidBetween(now.minusSeconds(11)));
        parentStop.getChildren().add(childStop);

        stopPlaceRepository.save(parentStop);

        childStop.setParentSiteRef(new SiteRefStructure(parentStop.getNetexId(), String.valueOf(parentStop.getVersion())));
        stopPlaceRepository.save(childStop);

        List<IdMappingDto> idMapping = quayRepository.findKeyValueMappingsForQuay(now, now, 0, 10);
        assertThat(idMapping).extracting(idMappingDto -> idMappingDto.netexId).contains(quay.getNetexId());
    }

    @Test
    public void findKeyValueMappingsForQuayReturnsNoQuayWithParentValidAtPointIntimeForImportedId() {

        String importedIdPosix = "104";
        String importedId = "YYY:Quay:" + importedIdPosix;

        StopPlace childStop = new StopPlace();
        childStop.setVersion(1L);

        Quay quay = new Quay();
        quay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);

        childStop.getQuays().add(quay);

        StopPlace notCurrentlyValidParentStop = new StopPlace();
        notCurrentlyValidParentStop.setParentStopPlace(true);
        notCurrentlyValidParentStop.setVersion(2L);
        notCurrentlyValidParentStop.setValidBetween(new ValidBetween(now.plusSeconds(11)));
        notCurrentlyValidParentStop.getChildren().add(childStop);

        stopPlaceRepository.save(notCurrentlyValidParentStop);

        childStop.setParentSiteRef(new SiteRefStructure(notCurrentlyValidParentStop.getNetexId(), String.valueOf(notCurrentlyValidParentStop.getVersion())));
        stopPlaceRepository.save(childStop);

        List<IdMappingDto> idMapping = quayRepository.findKeyValueMappingsForQuay(now, now, 0, 10);
        assertThat(idMapping).extracting(idMappingDto -> idMappingDto.netexId)
                .as("Quay " + quay.getNetexId() + " should not be returned in mapping as it belongs to a stop place with parent stop place wich is currently not valid")
                .doesNotContain(quay.getNetexId());
    }

    @Test
    public void findKeyValueMappingsForQuayReturnsOnlyQuaysValidAtPointInTimeForImportedId() {
        testFindKeyValueMappingsForQuayReturnsOnlyQuaysValidInInterval(ORIGINAL_ID_KEY);
    }

    @Test
    public void findKeyValueMappingsForQuayReturnsOnlyQuaysValidAtPointInTimeForMergedId() {
        testFindKeyValueMappingsForQuayReturnsOnlyQuaysValidInInterval(MERGED_ID_KEY);
    }

    @Test
    public void findIdMappingsForQuayReturnsQuayAssociatedWithStopPlace() {

        String importedIdPosix = "500";
        String importedId = "XXX:Quay:" + importedIdPosix;

        StopPlace stopPlace = new StopPlace();
        stopPlace.setVersion(1L);

        Quay quay = new Quay(new EmbeddableMultilingualString("Associated quay"));
        quay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);
        stopPlace.getQuays().add(quay);

        stopPlaceRepository.save(stopPlace);
        quayRepository.flush();

        List<JbvCodeMappingDto> mappings = quayRepository.findIdMappingsForQuay();

        assertThat(mappings)
                .extracting(dto -> dto.netexId)
                .as("Quay associated with a stop place should be included in the mapping")
                .contains(quay.getNetexId());
    }

    @Test
    public void findIdMappingsForQuayExcludesQuayNotAssociatedWithAnyStopPlace() {

        String importedIdPosix = "501";
        String importedId = "XXX:Quay:" + importedIdPosix;

        Quay orphanQuay = new Quay(new EmbeddableMultilingualString("Orphan quay"));
        orphanQuay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);
        orphanQuay.setVersion(1L);

        quayRepository.save(orphanQuay);
        quayRepository.flush();

        List<JbvCodeMappingDto> mappings = quayRepository.findIdMappingsForQuay();

        assertThat(mappings)
                .extracting(dto -> dto.netexId)
                .as("Quay not associated with any stop place should not be included in the mapping (DATA-2197)")
                .doesNotContain(orphanQuay.getNetexId());
    }

    @Test
    public void findIdMappingsForQuayExcludesQuayOfClosedStopPlace() {

        String importedId = "XXX:Quay:502";

        StopPlace closedStopPlace = new StopPlace();
        closedStopPlace.setVersion(1L);
        closedStopPlace.setValidBetween(new ValidBetween(now.minus(10, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS)));

        Quay closedQuay = new Quay(new EmbeddableMultilingualString("Quay of closed stop place"));
        closedQuay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);
        closedStopPlace.getQuays().add(closedQuay);

        stopPlaceRepository.save(closedStopPlace);
        quayRepository.flush();

        List<JbvCodeMappingDto> mappings = quayRepository.findIdMappingsForQuay();

        assertThat(mappings)
                .extracting(dto -> dto.netexId)
                .as("Quay of a closed stop place should not be included in the mapping")
                .doesNotContain(closedQuay.getNetexId());
    }

    @Test
    public void findIdMappingsForQuayMapsProducerIdOnlyToQuayOfOpenStopPlace() {

        String importedId = "XXX:Quay:503";

        StopPlace closedStopPlace = new StopPlace();
        closedStopPlace.setVersion(1L);
        closedStopPlace.setValidBetween(new ValidBetween(now.minus(10, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS)));
        Quay closedQuay = new Quay(new EmbeddableMultilingualString("Old quay"));
        closedQuay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);
        closedStopPlace.getQuays().add(closedQuay);
        stopPlaceRepository.save(closedStopPlace);

        StopPlace openStopPlace = new StopPlace();
        openStopPlace.setVersion(1L);
        openStopPlace.setValidBetween(new ValidBetween(now.minus(1, ChronoUnit.DAYS)));
        Quay openQuay = new Quay(new EmbeddableMultilingualString("New quay"));
        openQuay.getOrCreateValues(ORIGINAL_ID_KEY).add(importedId);
        openStopPlace.getQuays().add(openQuay);
        stopPlaceRepository.save(openStopPlace);

        quayRepository.flush();

        List<JbvCodeMappingDto> mappings = quayRepository.findIdMappingsForQuay();

        assertThat(mappings)
                .filteredOn(dto -> importedId.equals(dto.originalId))
                .extracting(dto -> dto.netexId)
                .as("A producer id must be mapped to a single netex id: the quay of the open stop place")
                .containsExactly(openQuay.getNetexId());
    }

    @Test
    public void findAllLatestVersionByNetexId() {
        Quay quay1Version1 = new Quay();
        quay1Version1.setNetexId("MOBIITI:Quay:8");
        quay1Version1.setVersion(1L);
        quayRepository.save(quay1Version1);

        Quay quay2Version1 = new Quay();
        quay2Version1.setNetexId("MOBIITI:Quay:755");
        quay2Version1.setVersion(1L);
        quayRepository.save(quay2Version1);

        Quay quay1Version2 = versionCreator.createCopy(quay1Version1, Quay.class);
        quay1Version2.setVersion(2L);

        quayRepository.save(quay1Version2);

        Quay quay2Version2 = versionCreator.createCopy(quay2Version1, Quay.class);
        quay2Version2.setVersion(2L);

        quayRepository.save(quay2Version2);

        quayRepository.flush();

        List<String> inputNetexIds = List.of("MOBIITI:Quay:8", "MOBIITI:Quay:755");

        List<Quay> quays = quayRepository.findAllLatestVersionByNetexId(inputNetexIds);

        assertThat(quays).isNotEmpty().hasSize(2);
        assertThat(quays).extracting("version").containsExactly(2L, 2L);
        assertThat(quays).extracting("netexId").containsExactlyInAnyOrder("MOBIITI:Quay:8", "MOBIITI:Quay:755");
    }

    public void testFindKeyValueMappingsForQuayReturnsOnlyQuaysValidInInterval(String orgIdKey) {
        String orgIdSuffix = "2";
        String orgId = "XXX:Quay:" + orgIdSuffix;

        StopPlace historicMatchingStopV1 = saveStop("NSR:StopPlace:1", 1l, now.minusSeconds(200), now.minusSeconds(10));
        Quay historicMatchingQuay = saveQuay(historicMatchingStopV1, "NSR:Quay:1", 1l, orgIdKey, orgId);

        StopPlace currentMatchingStop = saveStop("NSR:StopPlace:2", 1l, now.minusSeconds(10), null);
        Quay currentMatchingQuay = saveQuay(currentMatchingStop, "NSR:Quay:2", 1l, orgIdKey, orgId);

        List<IdMappingDto> currentMapping = quayRepository.findKeyValueMappingsForQuay(now, now, 0, 2000);
        assertEquals(1, currentMapping.size());
        assertEquals(orgId, currentMapping.get(0).originalId);
        assertEquals(currentMatchingQuay.getNetexId(), currentMapping.get(0).netexId);
        assertEquals(currentMatchingStop.getValidBetween().getFromDate(), currentMapping.get(0).validFrom);
        assertEquals(currentMatchingStop.getValidBetween().getToDate(), currentMapping.get(0).validTo);

        Instant hundredSecondsAgo = now.minusSeconds(100);
        List<IdMappingDto> historicMapping = quayRepository.findKeyValueMappingsForQuay(hundredSecondsAgo, hundredSecondsAgo, 0, 2000);
        assertEquals(1, historicMapping.size());
        assertEquals(orgId, historicMapping.get(0).originalId);
        assertEquals(historicMatchingQuay.getNetexId(), historicMapping.get(0).netexId);
        assertEquals(historicMatchingStopV1.getValidBetween().getFromDate(), historicMapping.get(0).validFrom);
        assertEquals(historicMatchingStopV1.getValidBetween().getToDate(), historicMapping.get(0).validTo);


        // No imported-ids or merged-ids are valid for point in time 300 seconds ago
        Instant threeHundredSecondsAgo = now.minusSeconds(300);
        assertTrue(quayRepository.findKeyValueMappingsForQuay(threeHundredSecondsAgo, threeHundredSecondsAgo, 0, 2000).isEmpty());

        List<IdMappingDto> allMappings = quayRepository.findKeyValueMappingsForQuay(hundredSecondsAgo, now, 0, 2000);
        assertEquals(2, allMappings.size());
    }

    private StopPlace saveStop(String id, Long version, Instant startOfPeriod, Instant endOfPeriod) {
        StopPlace stopPlace = new StopPlace();
        stopPlace.setVersion(version);
        stopPlace.setNetexId(id);
        stopPlace.setValidBetween(new ValidBetween(startOfPeriod, endOfPeriod));
        return stopPlaceRepository.save(stopPlace);
    }

    private Quay saveQuay(StopPlace stopPlace, String id, Long version, String orgIdKeyName, String orgId) {
        Quay quay = new Quay(new EmbeddableMultilingualString("Quay"));
        stopPlace.getQuays().add(quay);


        quay.setNetexId(id);
        quay.setVersion(version);
        quay.getKeyValues().put(orgIdKeyName, new Value(orgId));
        stopPlaceRepository.save(stopPlace);
        return quay;
    }
}