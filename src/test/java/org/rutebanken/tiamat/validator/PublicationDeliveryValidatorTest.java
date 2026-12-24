package org.rutebanken.tiamat.validator;


import jakarta.xml.bind.JAXBException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.rutebanken.netex.model.GeneralFrame;
import org.rutebanken.netex.model.General_VersionFrameStructure;
import org.rutebanken.netex.model.ObjectFactory;
import org.rutebanken.netex.model.Parking;
import org.rutebanken.netex.model.PublicationDeliveryStructure;
import org.rutebanken.netex.model.TypeOfFrameRefStructure;
import org.rutebanken.netex.model.ZoneRefStructure;
import org.rutebanken.tiamat.general.ImportErrorLimit;
import org.rutebanken.tiamat.netex.NetexConstants;
import org.rutebanken.tiamat.rest.netex.publicationdelivery.PublicationDeliveryUnmarshaller;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.xml.sax.SAXException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.rutebanken.tiamat.config.Messages.*;

@ExtendWith(MockitoExtension.class)
class PublicationDeliveryValidatorTest {

    private static final File NETEX_PARKING_XML_MORE_THAN_3_PARKING_LEVELS = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_3_or_more_parking_levels.xml");
    private static final File NETEX_PARKING_XML_3_OR_LESS_PARKING_LEVELS = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_3_or_less_parking_levels.xml");
    private static final File NETEX_PARKING_XML_ORGANISATION_INVALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_organisation_invalid.xml");
    private static final File NETEX_PARKING_XML_ORGANISATION_VALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_organisation_valid.xml");
    private static final File NETEX_PARKING_XML_GENERAL_ORGANISATION_INVALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_general_organisation_invalid.xml");
    private static final File NETEX_PARKING_XML_GENERAL_ORGANISATION_VALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_general_organisation_valid.xml");
    private static final File NETEX_PARKING_XML_TYPE_OF_FRAME_MISSING = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_tof_missing.xml");
    private static final File NETEX_PARKING_XML_TYPE_OF_FRAME_INVALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_tof_invalid.xml");
    private static final File NETEX_PARKING_XML_TYPE_OF_FRAME_VALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_tof_valid.xml");
    private static final File NETEX_PARKING_XML_TYPE_OF_FRAME_REF_INVALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_tof_ref_invalid.xml");
    private static final File NETEX_PARKING_XML_TYPE_OF_FRAME_REF_ONLY_VALID = new File("src/test/resources/manualImports/parkingsNetex/parkings_v1.2_tof_ref_only_valid.xml");
    private static final File NETEX_POI_TWO_VALID = new File("src/test/resources/manualImports/poiNetex/poi_two_valid.xml");
    private static final File NETEX_PARKING_MISSING_FIELDS_IN_COMPOSITE_FRAME = new File("src/test/resources/manualImports/parkingsNetex/parkings_missing_fields_in_composite_frame.xml");
    private static final File NETEX_PARKING_MORE_THAN_3_LEVELS_IN_SITE_FRAME = new File("src/test/resources/manualImports/parkingsNetex/parkings_more_than_3_levels_in_site_frame.xml");
    private final PublicationDeliveryUnmarshaller unmarshaller = new PublicationDeliveryUnmarshaller();

    @Mock
    private ParkingValidator mockParkingValidator;

    @Mock
    private PointOfInterestValidator mockPointOfInterestValidator;

    @InjectMocks
    private PublicationDeliveryValidator tested;

    PublicationDeliveryValidatorTest() throws IOException, SAXException {
    }

    @Test
    void givenParkingHasMoreThan3Levels_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_MORE_THAN_3_PARKING_LEVELS));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        Mockito.verify(mockParkingValidator, Mockito.times(4)).validate(any(), any(), eq(errors));

        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)).toList();
        assertEquals(1, expectedErrors.size(), "there should be one maximum parking depth validation error");
        assertArrayEquals(new Object[]{"FR:75056:Parking:1:LOC", 3, 4}, expectedErrors.get(0).getArguments(), "arguments should match");
    }

    @Test
    void givenNoParkingHasMoreThan3Levels_whenValidatingPublicationDelivery_thenDoesNotProduceValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_3_OR_LESS_PARKING_LEVELS));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        Mockito.verify(mockParkingValidator, Mockito.times(6)).validate(any(), any(), eq(errors));

        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)).toList();
        assertEquals(0, expectedErrors.size(), "there should not be any maximum parking depth validation error");
    }

    @Test
    void givenOrganisationIsInvalid_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_ORGANISATION_INVALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_COMPANY_NUMBER_REQUIRED)).toList();
        assertEquals(1, expectedErrors.size(), "there should be one company number required validation error");
        assertArrayEquals(new Object[]{"MOBI-ITI:Organisation:1"}, expectedErrors.get(0).getArguments(), "arguments should match");
    }

    @Test
    void givenOrganisationIsValid_whenValidatingPublicationDelivery_thenDoesNotProduceValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_ORGANISATION_VALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)).toList();
        assertEquals(0, expectedErrors.size(), "there should not be company number required validation error");
    }

    @Test
    void givenGeneralOrganisationIsInvalid_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_GENERAL_ORGANISATION_INVALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_COMPANY_NUMBER_REQUIRED)).toList();
        assertEquals(1, expectedErrors.size(), "there should be one company number required validation error");
        assertArrayEquals(new Object[]{"MOBI-ITI:GeneralOrganisation:1"}, expectedErrors.get(0).getArguments(), "arguments should match");
    }

    @Test
    void givenGeneralOrganisationIsValid_whenValidatingPublicationDelivery_thenDoesNotProduceValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_GENERAL_ORGANISATION_VALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)).toList();
        assertEquals(0, expectedErrors.size(), "there should not be company number required validation error");
    }

    @Test
    void givenTypeOfFrameIsMissing_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_TYPE_OF_FRAME_MISSING));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_TOF_REQUIRED)).toList();
        assertEquals(1, expectedErrors.size(), "there should be one type of frame required validation error");
        assertArrayEquals(new Object[]{"MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC", NetexConstants.NETEX_PARKING_TOF_ID}, expectedErrors.get(0).getArguments(), "arguments should match");
    }

    @Test
    void givenTypeOfFrameIsInvalid_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_TYPE_OF_FRAME_INVALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        List<FieldErrorRecordTest> expectedFieldErrors = List.of(
                new FieldErrorRecordTest("dataObjects.compositeFrameOrCommonFrame[0].value.typeOfFrameRef.ref", VALIDATION_TOF_REF_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_ID, "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC", "FR:TypeOfFrame:1"}),
                new FieldErrorRecordTest("dataObjects.compositeFrameOrCommonFrame[0].value.members.generalFrameMemberOrDataManagedObjectOrEntity_Entity[1].value.id", VALIDATION_TOF_ID_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_ID, "FR:TypeOfFrame:1", "FR:TypeOfFrame:1", "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC"}),
                new FieldErrorRecordTest("dataObjects.compositeFrameOrCommonFrame[0].value.members.generalFrameMemberOrDataManagedObjectOrEntity_Entity[1].value.version", VALIDATION_TOF_VERSION_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_VERSION, "FR:TypeOfFrame:1", "INVALID VERSION", "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC"}),
                new FieldErrorRecordTest("dataObjects.compositeFrameOrCommonFrame[0].value.members.generalFrameMemberOrDataManagedObjectOrEntity_Entity[1].value.name.value", VALIDATION_TOF_NAME_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_NAME, "FR:TypeOfFrame:1", "INVALID VALUE", "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC"}),
                new FieldErrorRecordTest("dataObjects.compositeFrameOrCommonFrame[0].value.members.generalFrameMemberOrDataManagedObjectOrEntity_Entity[1].value.description.value", VALIDATION_TOF_DESCRIPTION_INVALID, new Object[]{NetexConstants.NETEX_PARKING_TOF_DESCRIPTION, "FR:TypeOfFrame:1", "INVALID DESCRIPTION", "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC"})
        );
        for (FieldErrorRecordTest expectedError : expectedFieldErrors) {
            FieldError fe = errors.getFieldError(expectedError.field);
            assertNotNull(fe, "should be an error on field " + expectedError.field);
            assertEquals(expectedError.code, fe.getCode(), "error code should be " + expectedError.code);
            assertArrayEquals(expectedError.args, fe.getArguments(), "error args should be " + Arrays.toString(expectedError.args));
        }
    }

    @Test
    void givenTypeOfFrameIsValid_whenValidatingPublicationDelivery_thenDoesNotProduceValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_TYPE_OF_FRAME_VALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        List<String> expectedErrorCodes = List.of(VALIDATION_TOF_ID_INVALID, VALIDATION_TOF_VERSION_INVALID, VALIDATION_TOF_NAME_INVALID, VALIDATION_TOF_DESCRIPTION_INVALID);
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> expectedErrorCodes.contains(e.getCode())).toList();
        assertEquals(0, expectedErrors.size(), "there should no type of frame validation error");
    }

    @Test
    void givenTypeOfFrameRefIsInvalid_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_TYPE_OF_FRAME_REF_INVALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        FieldError fe = errors.getFieldError("dataObjects.compositeFrameOrCommonFrame[0].value.typeOfFrameRef.ref");
        assertNotNull(fe, "should be an error on the TypeOfFrameRef of the general frame");
        assertEquals(VALIDATION_TOF_REF_INVALID, fe.getCode());
        assertArrayEquals(new Object[]{NetexConstants.NETEX_PARKING_TOF_ID, "MOBI-ITI:GeneralFrame:NETEX_PARKING_20240403T130854Z:LOC", "FR:TypeOfFrame:NM_AO:LOC"}, fe.getArguments(), "arguments should match");
        assertEquals(0, errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_TOF_REQUIRED)).count(), "there should not be type of frame required validation error");
    }

    @Test
    void givenOnlyTypeOfFrameRefIsValid_whenValidatingPublicationDelivery_thenDoesNotProduceValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_XML_TYPE_OF_FRAME_REF_ONLY_VALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        assertFalse(errors.hasErrors(), "a TypeOfFrameRef 'FR:TypeOfFrame:NETEX_PARKING' without TypeOfFrame member should be valid: " + errors.getAllErrors());
    }

    @Test
    void givenSiteFrameHasPointsOfInterest_whenValidatingPublicationDelivery_thenDelegatesToPointOfInterestValidator() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_POI_TWO_VALID));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockPointOfInterestValidator).validate(any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        Mockito.verify(mockPointOfInterestValidator, Mockito.times(2)).validate(any(), eq(errors));
        Mockito.verifyNoInteractions(mockParkingValidator);
    }

    @Test
    void givenParkingsInSiteFrameInCompositeFrame_whenValidatingPublicationDelivery_thenParkingsAreAllChecked() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_MISSING_FIELDS_IN_COMPOSITE_FRAME));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        Mockito.verify(mockParkingValidator, Mockito.times(3)).validate(any(), any(), eq(errors));
    }

    @Test
    void givenParkingInSiteFrameHasMoreThan3Levels_whenValidatingPublicationDelivery_thenProducesValidationError() throws IOException, JAXBException, SAXException {
        // Arrange
        var pd = unmarshaller.unmarshal(new FileInputStream(NETEX_PARKING_MORE_THAN_3_LEVELS_IN_SITE_FRAME));
        Errors errors = new BeanPropertyBindingResult(pd, "");
        Mockito.doNothing().when(mockParkingValidator).validate(any(), any(), eq(errors));

        // Act
        tested.validate(pd, errors);

        // Assert
        var expectedErrors = errors.getFieldErrors().stream().filter(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)).toList();
        assertEquals(1, expectedErrors.size(), "there should be one maximum parking depth validation error");
        assertArrayEquals(new Object[]{"FR:75056:Parking:1:LOC", 3, 4}, expectedErrors.get(0).getArguments(), "arguments should match");
    }

    @Test
    void givenParentWithSeveralChildren_whenValidatingPublicationDelivery_thenDoesNotCountSiblingsAsLevels() {
        var factory = new ObjectFactory();
        var members = new General_VersionFrameStructure.Members()
                .withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(factory.createParking(new Parking().withId("parent")));
        for (String childId : List.of("child1", "child2", "child3")) {
            members.withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(factory.createParking(new Parking().withId(childId)
                    .withParentZoneRef(new ZoneRefStructure().withRef("parent"))));
        }
        var pd = new PublicationDeliveryStructure().withDataObjects(new PublicationDeliveryStructure.DataObjects()
                .withCompositeFrameOrCommonFrame(factory.createGeneralFrame(new GeneralFrame().withId("frame").withMembers(members))));
        Errors errors = new BeanPropertyBindingResult(pd, "");

        tested.validate(pd, errors);

        assertTrue(errors.getAllErrors().stream().noneMatch(e -> Objects.equals(e.getCode(), VALIDATION_MAXIMUM_PARKING_DEPTH_EXCEEDED)));
    }

    @Test
    void givenTooManyParkingDepthErrors_whenValidatingPublicationDelivery_thenStopsWhenErrorLimitIsExceeded() {
        var factory = new ObjectFactory();
        var members = new General_VersionFrameStructure.Members();
        for (int i = 0; i < ImportErrorLimit.MAX_ERRORS + 10; i++) {
            for (int level = 1; level <= 4; level++) {
                var parking = new Parking().withId(i + "-" + level);
                if (level > 1) {
                    parking.withParentZoneRef(new ZoneRefStructure().withRef(i + "-" + (level - 1)));
                }
                members.withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(factory.createParking(parking));
            }
        }
        var pd = new PublicationDeliveryStructure().withDataObjects(new PublicationDeliveryStructure.DataObjects()
                .withCompositeFrameOrCommonFrame(factory.createGeneralFrame(new GeneralFrame().withId("frame")
                        .withTypeOfFrameRef(new TypeOfFrameRefStructure().withRef(NetexConstants.NETEX_PARKING_TOF_ID)).withMembers(members))));
        Errors errors = new BeanPropertyBindingResult(pd, "");

        tested.validate(pd, errors);

        assertEquals(ImportErrorLimit.MAX_ERRORS + 1, errors.getErrorCount());
    }

    record FieldErrorRecordTest(String field, String code, Object[] args) {
    }

}
