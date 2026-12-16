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

package org.rutebanken.tiamat.netex.mapping;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.rutebanken.netex.model.*;
import org.rutebanken.netex.model.MultilingualString;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.model.AccessibilityAssessment;
import org.rutebanken.tiamat.model.AccessibilityLimitation;
import org.rutebanken.tiamat.model.AddressablePlaceRefStructure;
import org.rutebanken.tiamat.model.AlternativeName;
import org.rutebanken.tiamat.model.CountryRef;
import org.rutebanken.tiamat.model.GroupOfStopPlaces;
import org.rutebanken.tiamat.model.IanaCountryTldEnumeration;
import org.rutebanken.tiamat.model.LimitationStatusEnumeration;
import org.rutebanken.tiamat.model.NameTypeEnumeration;
import org.rutebanken.tiamat.model.PathLink;
import org.rutebanken.tiamat.model.Quay;
import org.rutebanken.tiamat.model.SiteFrame;
import org.rutebanken.tiamat.model.SiteRefStructure;
import org.rutebanken.tiamat.model.StopPlace;
import org.rutebanken.tiamat.model.StopPlacesInFrame_RelStructure;
import org.rutebanken.tiamat.model.TopographicPlace;
import org.rutebanken.tiamat.model.TopographicPlaceRefStructure;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.ORIGINAL_ID_KEY;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class NetexMapperTest extends TiamatIntegrationTest {

    private static final ObjectFactory netexObjectFactory = new ObjectFactory();

    @Autowired
    private NetexMapper netexMapper;

    @Test
    public void mapKeyValuesToInternalList() throws Exception {


        org.rutebanken.netex.model.StopPlace stopPlace = new org.rutebanken.netex.model.StopPlace()
                .withKeyList(
                        new KeyListStructure()
                                .withKeyValue(
                                        new KeyValueStructure()
                                                .withKey(ORIGINAL_ID_KEY)
                                                .withValue("KOL:StopPlace:123,BRA:StopPlace:123,RUT:StopPlace:123")
                                )
                );

        StopPlace tiamatStopPlace = netexMapper.mapToTiamatModel(stopPlace);


        assertThat(tiamatStopPlace.getOriginalIds())
                .hasSize(3);

    }


    @Test
    public void mapSiteFrameToNetexModel() throws Exception {
        org.rutebanken.tiamat.model.SiteFrame sourceSiteFrame = new org.rutebanken.tiamat.model.SiteFrame();

        StopPlacesInFrame_RelStructure stopPlacesInFrame_relStructure = new StopPlacesInFrame_RelStructure();

        StopPlace stopPlace = new StopPlace();
        stopPlace.setName(new EmbeddableMultilingualString("name", "en"));

        stopPlacesInFrame_relStructure.getStopPlace().add(stopPlace);

        sourceSiteFrame.setStopPlaces(stopPlacesInFrame_relStructure);

        org.rutebanken.netex.model.SiteFrame netexSiteFrame = netexMapper.mapToNetexModel(sourceSiteFrame);

        assertThat(netexSiteFrame).isNotNull();
        assertThat(netexSiteFrame.getStopPlaces().getStopPlace_().get(0).getValue().getName().getValue()).isEqualTo(stopPlace.getName().getValue());
    }

    @Test
    public void mapSiteFrameToInternalModel() throws Exception {
        org.rutebanken.netex.model.SiteFrame netexSiteFrame = new org.rutebanken.netex.model.SiteFrame();

        org.rutebanken.netex.model.StopPlacesInFrame_RelStructure stopPlacesInFrame_relStructure = new org.rutebanken.netex.model.StopPlacesInFrame_RelStructure();

        org.rutebanken.netex.model.StopPlace stopPlace = new org.rutebanken.netex.model.StopPlace();
        stopPlace.setName(new org.rutebanken.netex.model.MultilingualString()
                .withValue("stop place")
                .withLang("no"));

        String stopPlaceId = "1337";
        stopPlace.setId("AVI:StopPlace:" + stopPlaceId);

        stopPlacesInFrame_relStructure.getStopPlace_().add(netexObjectFactory.createStopPlace(stopPlace));
        netexSiteFrame.setStopPlaces(stopPlacesInFrame_relStructure);

        org.rutebanken.tiamat.model.SiteFrame actualSiteFrame = netexMapper.mapToTiamatModel(netexSiteFrame);

        assertThat(actualSiteFrame).isNotNull();
        assertThat(actualSiteFrame.getStopPlaces().getStopPlace().get(0).getName().getValue()).isEqualTo(stopPlace.getName().getValue());
    }

    @Test
    public void mapGroupOfStopPlacesToNetex() throws Exception {

        StopPlace stopPlace = new StopPlace();
        stopPlace.setNetexId("NSR:StopPlace:1");
        stopPlace.setName(new EmbeddableMultilingualString("stopPlace"));

        GroupOfStopPlaces groupOfStopPlaces = new GroupOfStopPlaces();
        groupOfStopPlaces.setNetexId("NSR:GroupOfStopPlaces:1");
        groupOfStopPlaces.getMembers().add(new StopPlaceReference(stopPlace.getNetexId()));
        groupOfStopPlaces.setChangedBy("Solem");
        groupOfStopPlaces.setVersion(2L);
        groupOfStopPlaces.setCreated(Instant.now());
        groupOfStopPlaces.setChanged(Instant.now());
        groupOfStopPlaces.setName(new EmbeddableMultilingualString("oh my gosp"));
        groupOfStopPlaces.setCentroid(geometryFactory.createPoint(new Coordinate(16,17)));

        AlternativeName alternativeName = new AlternativeName();
        alternativeName.setName(new EmbeddableMultilingualString("alternative name alias"));
        alternativeName.setNameType(NameTypeEnumeration.ALIAS);
        groupOfStopPlaces.getAlternativeNames().add(alternativeName);




        org.rutebanken.netex.model.GroupOfStopPlaces netexGroupOfStopPlaces = netexMapper.getFacade().map(groupOfStopPlaces, org.rutebanken.netex.model.GroupOfStopPlaces.class);

        assertThat(netexGroupOfStopPlaces).isNotNull();

        assertThat(netexGroupOfStopPlaces.getName().getValue())
                .as("name.value")
                .isEqualTo(groupOfStopPlaces.getName().getValue());

        assertThat(netexGroupOfStopPlaces.getAlternativeNames())
                .as("alternativeNames")
                .isNotNull();

        assertThat(netexGroupOfStopPlaces.getMembers())
                .as("members")
                .isNotNull();


        assertThat(netexGroupOfStopPlaces.getMembers().getStopPlaceRef())
                .as("stop place ref list")
                .isNotNull()
                .isNotEmpty()
                .extracting(spRef -> spRef.getValue().getRef())
                    .as("reference to stop place id")
                    .containsOnly(stopPlace.getNetexId());

        assertThat(netexGroupOfStopPlaces.getChanged()).as("changed").isNotNull();
        assertThat(netexGroupOfStopPlaces.getVersion()).as("version").isEqualTo(String.valueOf(groupOfStopPlaces.getVersion()));
    }


    @Test
    public void mapStopPlaceWithNameAndTopographicPlaceRefToNetex() throws Exception {
        StopPlace stopPlace = new StopPlace();
        stopPlace.setNetexId("stopplacenetexid");
        stopPlace.setName(new EmbeddableMultilingualString("name", "en"));
        stopPlace.setVersion(1L);

        TopographicPlace topographicPlace = new TopographicPlace(new EmbeddableMultilingualString("Asker"));
        topographicPlace.setVersion(1L);
        topographicPlace.setNetexId("netexidfortopoplace");
        stopPlace.setTopographicPlace(topographicPlace);

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);

        assertThat(netexStopPlace).isNotNull();
        assertThat(netexStopPlace.getName()).isNotNull();
        assertThat(netexStopPlace.getName().getValue()).isEqualTo(stopPlace.getName().getValue());
        assertThat(netexStopPlace.getTopographicPlaceRef()).isNotNull();
        assertThat(netexStopPlace.getTopographicPlaceRef().getRef()).isEqualTo(topographicPlace.getNetexId());
        assertThat(netexStopPlace.getTopographicPlaceRef().getVersion()).isEqualTo(String.valueOf(topographicPlace.getVersion()));
    }

    @Test
    public void mapStopPlaceToInternalWithId() throws Exception {
        org.rutebanken.netex.model.StopPlace netexStopPlace = new org.rutebanken.netex.model.StopPlace();
        netexStopPlace.setId("NSR:StopPlace:1339");

        org.rutebanken.tiamat.model.StopPlace tiamatStopPlace = netexMapper.mapToTiamatModel(netexStopPlace);

        assertThat(tiamatStopPlace).isNotNull();
        assertThat(tiamatStopPlace.getNetexId()).isEqualTo(netexStopPlace.getId());
    }

    @Test
    public void mapStopPlaceWithKeyValuesToNetex() throws Exception {

        StopPlace stopPlace = new StopPlace();

        String originalId = "OPP:StopArea:123";


        stopPlace.getKeyValues().put(ORIGINAL_ID_KEY, new Value(originalId));

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);
        assertThat(netexStopPlace.getKeyList()).isNotNull();
        assertThat(netexStopPlace.getKeyList().getKeyValue()).isNotNull();
        assertThat(netexStopPlace.getKeyList().getKeyValue()).isNotEmpty();
        assertThat(netexStopPlace.getKeyList().getKeyValue()).extracting("key").contains(ORIGINAL_ID_KEY);
        assertThat(netexStopPlace.getKeyList().getKeyValue()).extracting("value").contains(originalId);
    }

    /**
     * Usually, a stop place's ID field will be moved to key value.
     * But when the stop place already has key values, we should map them to tiamat's keyValues.
     */
    @Test
    public void mapStopPlaceWithKeyValuesToTiamat() throws Exception {
        String originalId = "OPP:StopArea:123";
        org.rutebanken.netex.model.StopPlace netexStopPlace = new org.rutebanken.netex.model.StopPlace()
                .withKeyList(
                        new KeyListStructure().withKeyValue(
                                new KeyValueStructure()
                                        .withKey(ORIGINAL_ID_KEY)
                                        .withValue(originalId)));

        StopPlace tiamatStopPlace = netexMapper.mapToTiamatModel(netexStopPlace);
        assertThat(tiamatStopPlace.getKeyValues()).isNotNull();
        assertThat(tiamatStopPlace.getKeyValues()).containsKey(ORIGINAL_ID_KEY);
        assertThat(tiamatStopPlace.getKeyValues().get(ORIGINAL_ID_KEY).getItems().contains(originalId));
    }

    @Test
    public void mapStopPlaceToInternalWithName() throws Exception {
        org.rutebanken.netex.model.StopPlace netexStopPlace = new org.rutebanken.netex.model.StopPlace();
        org.rutebanken.netex.model.MultilingualString name = new org.rutebanken.netex.model.MultilingualString();
        name.setValue("stop place ");
        name.setLang("no");
        name.setTextIdType("");
        netexStopPlace.setName(name);

        org.rutebanken.tiamat.model.StopPlace tiamatStopPlace = netexMapper.mapToTiamatModel(netexStopPlace);

        assertThat(tiamatStopPlace).isNotNull();
        assertThat(tiamatStopPlace.getName().getValue()).isEqualTo(netexStopPlace.getName().getValue());

    }

    @Test
    public void mapStopPlaceInternalIdToNetexId() {
        StopPlace tiamatStopPlace = new StopPlace();
        tiamatStopPlace.setNetexId("NSR:StopPlace:123456");

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(tiamatStopPlace);

        assertThat(netexStopPlace.getId()).isEqualTo("NSR:StopPlace:123456");
    }

    /**
     * Ignored because the logic for handling incoming NSR IDs must be implemented differently.
     */
    @Disabled
    @Test
    public void mapNetexQuayIdToInternal() {
        org.rutebanken.netex.model.Quay netexQuay = new org.rutebanken.netex.model.Quay();

        String netexId = "NSR:Quay:12345";
        netexQuay.setId(netexId);

        org.rutebanken.tiamat.model.Quay tiamatQuay = netexMapper.mapToTiamatModel(netexQuay);

        assertThat(tiamatQuay.getNetexId()).isEqualTo("NSR:Quay:12345");
    }

    @Test
    public void mapInternalQuayIdToNetex() {

        org.rutebanken.tiamat.model.Quay tiamatQuay = new org.rutebanken.tiamat.model.Quay();
        String netexId = "NSR:Quay:" + 1234567;
        tiamatQuay.setNetexId(netexId);

        org.rutebanken.netex.model.Quay netexQuay = netexMapper.mapToNetexModel(tiamatQuay);
        assertThat(netexQuay.getId()).isNotNull();
        assertThat(netexQuay.getId()).isEqualTo(netexId);
    }

    @Test
    public void mapStopPlaceWithQuayToNetex() {
        org.rutebanken.tiamat.model.StopPlace stopPlace = new StopPlace();

        String netexId = "NSR:Quay:" + 1234567;
        org.rutebanken.tiamat.model.Quay tiamatQuay = new org.rutebanken.tiamat.model.Quay();
        tiamatQuay.setNetexId(netexId);
        tiamatQuay.setName(new EmbeddableMultilingualString("nom","fr"));
        tiamatQuay.getKeyValues().put("imported-name",new Value("nom"));

        stopPlace.getQuays().add(tiamatQuay);

        org.rutebanken.netex.model.StopPlace actualStop = netexMapper.mapToNetexModel(stopPlace);

        org.rutebanken.netex.model.Quay actualQuay = actualStop.getQuays().getQuayRefOrQuay().stream()
                .filter(object -> object.getValue() instanceof org.rutebanken.netex.model.Quay)
                .map(object -> ((org.rutebanken.netex.model.Quay) object.getValue()))
                .findFirst()
                .get();

        assertThat(actualQuay.getId()).isEqualTo(netexId);

    }

    @Test
    public void countryRefMappedToNetex() {
        SiteFrame tiamatSiteFrame = new SiteFrame();
        TopographicPlace topographicPlace = new TopographicPlace();

        topographicPlace.setNetexId("1");
        CountryRef countryRef = new CountryRef();
        countryRef.setRef(IanaCountryTldEnumeration.ZM);
        topographicPlace.setCountryRef(countryRef);

        tiamatSiteFrame
                .getTopographicPlaces()
                .getTopographicPlace()
                .add(topographicPlace);

        org.rutebanken.netex.model.SiteFrame netexSiteFrame = netexMapper.mapToNetexModel(tiamatSiteFrame);


        assertThat(netexSiteFrame).isNotNull();
        assertThat(netexSiteFrame.getTopographicPlaces().getTopographicPlace()).isNotEmpty();

        org.rutebanken.netex.model.TopographicPlace netexTopographicPlace = netexSiteFrame.getTopographicPlaces().getTopographicPlace().get(0);
        assertThat(netexTopographicPlace.getCountryRef()).as("Reference to country shall not be null").isNotNull();
        assertThat(netexTopographicPlace.getCountryRef().getRef()).isEqualTo(org.rutebanken.netex.model.IanaCountryTldEnumeration.ZM);


    }

    @Test
    public void mapCountyRefsFromMunicipalitiesFromTiamatToNetex() {
        SiteFrame tiamatSiteFrame = new SiteFrame();

        CountryRef countryRef = new CountryRef();
        countryRef.setRef(IanaCountryTldEnumeration.ZM);

        TopographicPlace county = new TopographicPlace(new EmbeddableMultilingualString("Akershus"));
        county.setCountryRef(countryRef);
        county.setNetexId("1L");

        TopographicPlace municipality = new TopographicPlace(new EmbeddableMultilingualString("Asker"));
        municipality.setParentTopographicPlaceRef(new TopographicPlaceRefStructure(county));
        municipality.setNetexId("2L");

        tiamatSiteFrame
                .getTopographicPlaces()
                .getTopographicPlace()
                .add(municipality);

        tiamatSiteFrame
                .getTopographicPlaces()
                .getTopographicPlace()
                .add(county);

        org.rutebanken.netex.model.SiteFrame netexSiteFrame = netexMapper.mapToNetexModel(tiamatSiteFrame);


        assertThat(netexSiteFrame).isNotNull();
        assertThat(netexSiteFrame.getTopographicPlaces().getTopographicPlace()).isNotEmpty();

        org.rutebanken.netex.model.TopographicPlace netexMunicipality = netexSiteFrame.getTopographicPlaces().getTopographicPlace().get(0);
        assertThat(netexMunicipality).isNotNull();
        assertThat(netexMunicipality.getParentTopographicPlaceRef()).describedAs("The municipality should have a reference to the parent topographic place").isNotNull();
        assertThat(netexMunicipality.getParentTopographicPlaceRef().getRef()).isEqualTo(county.getNetexId());
    }

    @Test
    public void mapCountyRefsFromMunicipalitiesFromNetexToTiamat() {
        org.rutebanken.netex.model.SiteFrame netexSiteFrame = new org.rutebanken.netex.model.SiteFrame();
        netexSiteFrame.withTopographicPlaces(new TopographicPlacesInFrame_RelStructure());

        org.rutebanken.netex.model.CountryRef countryRef = new org.rutebanken.netex.model.CountryRef();
        countryRef.setRef(org.rutebanken.netex.model.IanaCountryTldEnumeration.ZM);

        org.rutebanken.netex.model.TopographicPlace county = new org.rutebanken.netex.model.TopographicPlace();
        county.setId("NSR:TopographicPlace:1");
        county.setName(new MultilingualString().withValue("Akershus"));
        county.withCountryRef(countryRef);

        org.rutebanken.netex.model.TopographicPlace municipality = new org.rutebanken.netex.model.TopographicPlace();
        municipality.setId("NSR:TopographicPlace:2");
        municipality.setName(new MultilingualString().withValue("Asker"));
        municipality.withParentTopographicPlaceRef(
                new org.rutebanken.netex.model.TopographicPlaceRefStructure().withRef(county.getId())
        );

        netexSiteFrame
                .getTopographicPlaces()
                .getTopographicPlace()
                .add(municipality);

        netexSiteFrame
                .getTopographicPlaces()
                .getTopographicPlace()
                .add(county);

        // To be able to look up NSR references, we need to persist municipality and county
        TopographicPlace tiamatCounty = new TopographicPlace(new EmbeddableMultilingualString(county.getName().getValue()));
        tiamatCounty.setNetexId(county.getId());
        topographicPlaceRepository.save(tiamatCounty);

        TopographicPlace tiamatMunicipality = new TopographicPlace(new EmbeddableMultilingualString(municipality.getName().getValue()));
        tiamatMunicipality.setNetexId(municipality.getId());
        tiamatMunicipality.setParentTopographicPlaceRef(new TopographicPlaceRefStructure(tiamatCounty));
        topographicPlaceRepository.save(tiamatMunicipality);


        SiteFrame tiamatSiteFrame = netexMapper.mapToTiamatModel(netexSiteFrame);

        assertThat(netexSiteFrame).isNotNull();
        assertThat(netexSiteFrame.getTopographicPlaces().getTopographicPlace()).isNotEmpty();

        TopographicPlace actualTiamatMunicipality = tiamatSiteFrame.getTopographicPlaces().getTopographicPlace().get(0);
        assertThat(actualTiamatMunicipality).isNotNull();
        assertThat(actualTiamatMunicipality.getParentTopographicPlaceRef())
                .describedAs("The municipality should have a parent topographic place").isNotNull();
        assertThat(actualTiamatMunicipality.getParentTopographicPlaceRef().getRef()).isEqualTo(county.getId());
    }


    @Test
    public void mapStopPlaceWithAccessibilityAssessmentToTiamat() {
        org.rutebanken.netex.model.StopPlace netexStopPlace = new org.rutebanken.netex.model.StopPlace();
        netexStopPlace.setAccessibilityAssessment(createNetexAccessibilityAssessment());

        assertThat(netexStopPlace.getAccessibilityAssessment()).isNotNull();
        assertThat(netexStopPlace.getAccessibilityAssessment().getLimitations()).isNotNull();

        StopPlace tiamatStopPlace = netexMapper.mapToTiamatModel(netexStopPlace);

        assertThat(tiamatStopPlace).isNotNull();
        assertThat(tiamatStopPlace.getAccessibilityAssessment()).isNotNull();
        assertThat(tiamatStopPlace.getAccessibilityAssessment().getLimitations()).isNotNull();
    }

    protected org.rutebanken.netex.model.AccessibilityAssessment createNetexAccessibilityAssessment() {
        org.rutebanken.netex.model.AccessibilityAssessment accessibilityAssessment = new org.rutebanken.netex.model.AccessibilityAssessment();

        org.rutebanken.netex.model.AccessibilityLimitation accessibilityLimitation = new org.rutebanken.netex.model.AccessibilityLimitation();
        accessibilityLimitation.setWheelchairAccess(org.rutebanken.netex.model.LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setLiftFreeAccess(org.rutebanken.netex.model.LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setEscalatorFreeAccess(org.rutebanken.netex.model.LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setAudibleSignalsAvailable(org.rutebanken.netex.model.LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setStepFreeAccess(org.rutebanken.netex.model.LimitationStatusEnumeration.TRUE);
        AccessibilityLimitations_RelStructure limitationsRelStructure = new AccessibilityLimitations_RelStructure();


        limitationsRelStructure.setAccessibilityLimitation(accessibilityLimitation);
        accessibilityAssessment.setLimitations(limitationsRelStructure);
        return accessibilityAssessment;
    }

    @Test
    public void mapStopPlaceWithAccessibilityAssessmentToNetex() {
        StopPlace tiamatStopPlace = new StopPlace();
        tiamatStopPlace.setAccessibilityAssessment(createAccessibilityAssessment());

        assertThat(tiamatStopPlace.getAccessibilityAssessment()).isNotNull();
        assertThat(tiamatStopPlace.getAccessibilityAssessment().getLimitations()).isNotNull();

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(tiamatStopPlace);

        assertThat(netexStopPlace).isNotNull();
        assertThat(netexStopPlace.getAccessibilityAssessment()).isNotNull();
        assertThat(netexStopPlace.getAccessibilityAssessment().getLimitations()).isNotNull();
        assertThat(netexStopPlace.getAccessibilityAssessment().getLimitations().getAccessibilityLimitation()).isNotNull();
    }

    @Test
    public void mapQuayAccessibilityAccessmentAssertNotNull() {
        Quay quay = new Quay();

        AccessibilityAssessment accessibilityAssessment = new AccessibilityAssessment();
        accessibilityAssessment.setMobilityImpairedAccess(null);

        quay.setAccessibilityAssessment(accessibilityAssessment);
        org.rutebanken.netex.model.Quay netexQuay = netexMapper.mapToNetexModel(quay);

        assertThat(netexQuay.getAccessibilityAssessment()).isNotNull();
        assertThat(netexQuay.getAccessibilityAssessment().getMobilityImpairedAccess())
                .as("mobilityImpairedAccess")
                .isNotNull()
                .isEqualByComparingTo(org.rutebanken.netex.model.LimitationStatusEnumeration.UNKNOWN);

    }

    protected AccessibilityAssessment createAccessibilityAssessment() {
        AccessibilityAssessment accessibilityAssessment = new AccessibilityAssessment();

        AccessibilityLimitation accessibilityLimitation = new AccessibilityLimitation();
        accessibilityLimitation.setWheelchairAccess(LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setLiftFreeAccess(LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setEscalatorFreeAccess(LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setAudibleSignalsAvailable(LimitationStatusEnumeration.TRUE);
        accessibilityLimitation.setStepFreeAccess(LimitationStatusEnumeration.TRUE);

        List<AccessibilityLimitation> limitations = new ArrayList<>();
        limitations.add(accessibilityLimitation);
        accessibilityAssessment.setLimitations(limitations);
        return accessibilityAssessment;
    }

    @Test
    public void accessibilityAssesmentIdToNetex() throws Exception {
        AccessibilityAssessment accessibilityAssessment = new AccessibilityAssessment();
        accessibilityAssessment.setNetexId("NSR:AccessibilityAssesment:123124");

        StopPlace stopPlace = new StopPlace();
        stopPlace.setNetexId("NSR:StopPlace:321123");
        stopPlace.setAccessibilityAssessment(accessibilityAssessment);

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);

        org.rutebanken.netex.model.AccessibilityAssessment netexAccessibilityAssesment = netexStopPlace.getAccessibilityAssessment();

        assertThat(netexAccessibilityAssesment.getId()).isNotEmpty();
        assertThat(netexAccessibilityAssesment.getId()).isEqualToIgnoringCase("NSR:AccessibilityAssesment:123124");
    }

    @Test
    public void pathLinkToNetex() throws Exception {
        PathLink pathLink = new PathLink(
                new PathLinkEnd(new AddressablePlaceRefStructure("NSR:StopPlace:1", "1")),
                new PathLinkEnd(new AddressablePlaceRefStructure("NSR:StopPlace:2", "1")));
        pathLink.setNetexId("NSR:PathLink:1");
        pathLink.setVersion(2L);

        org.rutebanken.netex.model.PathLink netexPathLink = netexMapper.mapToNetexModel(pathLink);
        assertThat(netexPathLink.getId()).isEqualTo(pathLink.getNetexId());
        assertThat(netexPathLink.getVersion()).as("version").isEqualTo(String.valueOf(pathLink.getVersion()));
        assertThat(netexPathLink.getTo()).isNotNull();
        assertThat(netexPathLink.getFrom()).isNotNull();

        assertThat(netexPathLink.getFrom().getPlaceRef().getRef()).isEqualTo(pathLink.getFrom().getPlaceRef().getRef());
        assertThat(netexPathLink.getFrom().getPlaceRef().getVersion()).isEqualTo(pathLink.getFrom().getPlaceRef().getVersion());

        assertThat(netexPathLink.getTo().getPlaceRef().getRef()).isEqualTo(pathLink.getTo().getPlaceRef().getRef());
        assertThat(netexPathLink.getTo().getPlaceRef().getVersion()).isEqualTo(pathLink.getTo().getPlaceRef().getVersion());
    }

    @Test
    public void mapAdjacentSitesToNetex() throws Exception {

        StopPlace stopPlace = new StopPlace();
        stopPlace.getAdjacentSites().add(new SiteRefStructure("NSR:StopPlace:1"));

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);

        SiteRefs_RelStructure siteRefs_relStructure = netexStopPlace.getAdjacentSites();


        assertThat(siteRefs_relStructure).isNotNull();

        assertThat(siteRefs_relStructure.getSiteRef()).isNotEmpty();

        org.rutebanken.netex.model.SiteRefStructure firstSiteRef = siteRefs_relStructure.
                getSiteRef().
                get(0)
                .getValue();

        assertThat(firstSiteRef)
                .as("First site ref")
                .isNotNull();

        assertThat(
                firstSiteRef.getRef())
                .isEqualTo("NSR:StopPlace:1");
    }

    @Test
    public void mapParkingInfoLinksCardsAcceptedReservationAndTypesOfPaymentMethodRoundTrip() {
        org.rutebanken.netex.model.Parking netexParking = new org.rutebanken.netex.model.Parking()
                .withId("FR:44109:Parking:23638:LOC")
                .withVersion("1")
                .withInfoLinks(new org.rutebanken.netex.model.GroupOfEntities_VersionStructure.InfoLinks()
                        .withInfoLink(new InfoLinkStructure().withValue("https://fr.parkindigo.com/parking/patriarches")))
                .withCardsAccepted("VISA", "MASTERCARD", "CB")
                .withParkingReservation(org.rutebanken.netex.model.ParkingReservationEnumeration.REGISTRATION_REQUIRED)
                .withTypesOfPaymentMethod(new TypeOfPaymentMethodRefs_RelStructure()
                        .withTypeOfPaymentMethodRef(new TypeOfPaymentMethodRef().withRef("FR:TypeOfPaymentMethod:VISA").withVersionRef("1")));

        org.rutebanken.tiamat.model.Parking tiamatParking = netexMapper.mapToNetexModel(netexParking);
        netexMapper.parseToSetTypeOfPaymentMethods(netexParking, tiamatParking, java.util.Map.of());

        assertThat(tiamatParking.getUrl()).isEqualTo("https://fr.parkindigo.com/parking/patriarches");
        assertThat(tiamatParking.getCardsAccepted()).containsExactly("VISA", "MASTERCARD", "CB");
        assertThat(tiamatParking.getParkingReservation()).isEqualTo(org.rutebanken.tiamat.model.ParkingReservationEnumeration.REGISTRATION_REQUIRED);
        assertThat(tiamatParking.getTypeOfPaymentMethods()).hasSize(1);
        assertThat(tiamatParking.getTypeOfPaymentMethods().getFirst().getNetexId()).isEqualTo("FR:TypeOfPaymentMethod:VISA");
        assertThat(tiamatParking.getTypeOfPaymentMethods().getFirst().getName()).isNull();

        org.rutebanken.netex.model.Parking exported = netexMapper.mapToNetexModel(tiamatParking);

        assertThat(exported.getInfoLinks().getInfoLink()).extracting(InfoLinkStructure::getValue)
                .containsExactly("https://fr.parkindigo.com/parking/patriarches");
        assertThat(exported.getUrl()).isNull();
        assertThat(exported.getCardsAccepted()).containsExactly("VISA", "MASTERCARD", "CB");
        assertThat(exported.getParkingReservation()).isEqualTo(org.rutebanken.netex.model.ParkingReservationEnumeration.REGISTRATION_REQUIRED);
    }

    @Test
    public void mapParkingValidityConditionsWithSeveralDaysOfWeekAndHolidayTypesRoundTrip() {
        org.rutebanken.netex.model.DayType closedDayType = new org.rutebanken.netex.model.DayType()
                .withId("FR:DayType:03:Qpark")
                .withVersion("any")
                .withProperties(new PropertiesOfDay_RelStructure().withPropertyOfDay(new PropertyOfDay()
                        .withDaysOfWeek(org.rutebanken.netex.model.DayOfWeekEnumeration.SUNDAY, org.rutebanken.netex.model.DayOfWeekEnumeration.SATURDAY)
                        .withHolidayTypes(org.rutebanken.netex.model.HolidayTypeEnumeration.NATIONAL_HOLIDAY)));
        org.rutebanken.netex.model.AvailabilityCondition closedCondition = new org.rutebanken.netex.model.AvailabilityCondition()
                .withId("FR:org.rutebanken.netex.model.AvailabilityCondition:02:Qpark")
                .withVersion("any")
                .withIsAvailable(false)
                .withDayTypes(new DayTypes_RelStructure().withDayTypeRefOrDayType_(new ObjectFactory().createDayType(closedDayType)));

        org.rutebanken.netex.model.Parking netexParking = new org.rutebanken.netex.model.Parking()
                .withId("FR:44109:Parking:23638:LOC")
                .withVersion("1")
                .withValidityConditions(new ValidityConditions_RelStructure()
                        .withValidityConditionRefOrValidBetweenOrValidityCondition_(new ObjectFactory().createAvailabilityCondition(closedCondition)));

        org.rutebanken.tiamat.model.Parking tiamatParking = netexMapper.mapToNetexModel(netexParking);

        org.rutebanken.tiamat.model.DayType tiamatDayType = tiamatParking.getAvailabilityConditions().iterator().next().getDayTypes().iterator().next();
        assertThat(tiamatDayType.getDaysOfWeek()).containsExactly(org.rutebanken.tiamat.model.DayOfWeekEnumeration.SUNDAY, org.rutebanken.tiamat.model.DayOfWeekEnumeration.SATURDAY);
        assertThat(tiamatDayType.getHolidayTypes()).containsExactly(org.rutebanken.tiamat.model.HolidayTypeEnumeration.NATIONAL_HOLIDAY);

        org.rutebanken.netex.model.Parking exported = netexMapper.mapToNetexModel(tiamatParking);

        org.rutebanken.netex.model.AvailabilityCondition exportedCondition = (org.rutebanken.netex.model.AvailabilityCondition) ((jakarta.xml.bind.JAXBElement<?>) exported.getValidityConditions()
                .getValidityConditionRefOrValidBetweenOrValidityCondition_().getFirst()).getValue();
        assertThat(exportedCondition.isIsAvailable()).isFalse();
        org.rutebanken.netex.model.DayType exportedDayType = (org.rutebanken.netex.model.DayType) exportedCondition.getDayTypes().getDayTypeRefOrDayType_().getFirst().getValue();
        PropertyOfDay exportedProperty = exportedDayType.getProperties().getPropertyOfDay().getFirst();
        assertThat(exportedProperty.getDaysOfWeek()).containsExactly(org.rutebanken.netex.model.DayOfWeekEnumeration.SUNDAY, org.rutebanken.netex.model.DayOfWeekEnumeration.SATURDAY);
        assertThat(exportedProperty.getHolidayTypes()).containsExactly(org.rutebanken.netex.model.HolidayTypeEnumeration.NATIONAL_HOLIDAY);
    }

    @Test
    public void mapParkingWithEmptyPlaceEquipmentsShouldOmitPlaceEquipments() {
        org.rutebanken.tiamat.model.Parking parking = new org.rutebanken.tiamat.model.Parking();
        parking.setNetexId("MOBIITI:Parking:1");
        parking.getKeyValues().put(ORIGINAL_ID_KEY, new org.rutebanken.tiamat.model.Value("FR:12345:Parking:1:LOC"));
        parking.setPlaceEquipments(new org.rutebanken.tiamat.model.PlaceEquipment());

        org.rutebanken.netex.model.Parking netexParking = netexMapper.getFacade().map(parking, org.rutebanken.netex.model.Parking.class);

        assertThat(netexParking.getPlaceEquipments()).isNull();
    }

    @Test
    public void mapParkingWithInstalledEquipmentShouldKeepPlaceEquipments() {
        org.rutebanken.tiamat.model.Parking parking = new org.rutebanken.tiamat.model.Parking();
        parking.setNetexId("MOBIITI:Parking:2");
        parking.getKeyValues().put(ORIGINAL_ID_KEY, new org.rutebanken.tiamat.model.Value("FR:12345:Parking:2:LOC"));
        org.rutebanken.tiamat.model.PlaceEquipment placeEquipment = new org.rutebanken.tiamat.model.PlaceEquipment();
        org.rutebanken.tiamat.model.CycleStorageEquipment cycleStorageEquipment = new org.rutebanken.tiamat.model.CycleStorageEquipment();
        cycleStorageEquipment.setNetexId("MOBIITI:CycleStorageEquipment:1");
        placeEquipment.getInstalledEquipment().add(cycleStorageEquipment);
        parking.setPlaceEquipments(placeEquipment);

        org.rutebanken.netex.model.Parking netexParking = netexMapper.getFacade().map(parking, org.rutebanken.netex.model.Parking.class);

        assertThat(netexParking.getPlaceEquipments()).isNotNull();
        assertThat(netexParking.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment()).hasSize(1);
    }

    @Test
    public void mapParkingAreaWithEmptyPlaceEquipmentsShouldOmitPlaceEquipments() {
        org.rutebanken.tiamat.model.Parking parking = new org.rutebanken.tiamat.model.Parking();
        parking.setNetexId("MOBIITI:Parking:3");
        parking.getKeyValues().put(ORIGINAL_ID_KEY, new org.rutebanken.tiamat.model.Value("FR:12345:Parking:3:LOC"));
        org.rutebanken.tiamat.model.ParkingArea parkingArea = new org.rutebanken.tiamat.model.ParkingArea();
        parkingArea.setNetexId("MOBIITI:ParkingArea:1");
        parkingArea.setSpecificParkingAreaUsage(org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.NONE);
        parkingArea.setPlaceEquipments(new org.rutebanken.tiamat.model.PlaceEquipment());
        parking.setParkingAreas(new ArrayList<>(List.of(parkingArea)));

        org.rutebanken.netex.model.Parking netexParking = netexMapper.getFacade().map(parking, org.rutebanken.netex.model.Parking.class);

        assertThat(netexParking.getParkingAreas().getParkingAreaRefOrParkingArea_()).hasSize(1);
        Object netexParkingArea = netexParking.getParkingAreas().getParkingAreaRefOrParkingArea_().get(0).getValue();
        assertThat(netexParkingArea).isExactlyInstanceOf(org.rutebanken.netex.model.ParkingArea.class);
        assertThat(((org.rutebanken.netex.model.ParkingArea) netexParkingArea).getPlaceEquipments()).isNull();
    }

    @Test
    public void mapStopPlaceWithEmptyPlaceEquipmentsShouldOmitPlaceEquipments() {
        StopPlace stopPlace = new StopPlace();
        stopPlace.setNetexId("NSR:StopPlace:1");
        stopPlace.setPlaceEquipments(new org.rutebanken.tiamat.model.PlaceEquipment());

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);

        assertThat(netexStopPlace.getPlaceEquipments()).isNull();
        assertThat(stopPlace.getPlaceEquipments())
                .as("tiamat entity must not be modified during export")
                .isNotNull();
    }

    @Test
    public void mapStopPlaceWithInstalledEquipmentShouldKeepPlaceEquipments() {
        StopPlace stopPlace = new StopPlace();
        stopPlace.setNetexId("NSR:StopPlace:2");
        stopPlace.setPlaceEquipments(placeEquipmentWithShelter("NSR:ShelterEquipment:1"));

        org.rutebanken.netex.model.StopPlace netexStopPlace = netexMapper.mapToNetexModel(stopPlace);

        assertThat(netexStopPlace.getPlaceEquipments()).isNotNull();
        assertThat(netexStopPlace.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment()).hasSize(1);
    }

    @Test
    public void mapQuayWithEmptyPlaceEquipmentsShouldOmitPlaceEquipments() {
        Quay quay = new Quay();
        quay.setNetexId("NSR:Quay:1");
        quay.setPlaceEquipments(new org.rutebanken.tiamat.model.PlaceEquipment());

        org.rutebanken.netex.model.Quay netexQuay = netexMapper.mapToNetexModel(quay);

        assertThat(netexQuay.getPlaceEquipments()).isNull();
        assertThat(quay.getPlaceEquipments())
                .as("tiamat entity must not be modified during export")
                .isNotNull();
    }

    @Test
    public void mapQuayWithInstalledEquipmentShouldKeepPlaceEquipments() {
        Quay quay = new Quay();
        quay.setNetexId("NSR:Quay:2");
        quay.setPlaceEquipments(placeEquipmentWithShelter("NSR:ShelterEquipment:2"));

        org.rutebanken.netex.model.Quay netexQuay = netexMapper.mapToNetexModel(quay);

        assertThat(netexQuay.getPlaceEquipments()).isNotNull();
        assertThat(netexQuay.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment()).hasSize(1);
    }

    private org.rutebanken.tiamat.model.PlaceEquipment placeEquipmentWithShelter(String shelterNetexId) {
        org.rutebanken.tiamat.model.PlaceEquipment placeEquipment = new org.rutebanken.tiamat.model.PlaceEquipment();
        org.rutebanken.tiamat.model.ShelterEquipment shelterEquipment = new org.rutebanken.tiamat.model.ShelterEquipment();
        shelterEquipment.setNetexId(shelterNetexId);
        placeEquipment.getInstalledEquipment().add(shelterEquipment);
        return placeEquipment;
    }
}
