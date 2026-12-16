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

package org.rutebanken.tiamat.exporter;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.rutebanken.netex.model.*;
import org.rutebanken.netex.validation.NeTExValidator;
import org.rutebanken.tiamat.domain.Provider;
import org.rutebanken.tiamat.exporter.async.NetexMappingIterator;
import org.rutebanken.tiamat.exporter.async.ParentStopFetchingIterator;
import org.rutebanken.tiamat.exporter.params.ExportParams;
import org.rutebanken.tiamat.exporter.params.TiamatVehicleModeStopPlacetypeMapping;
import org.rutebanken.tiamat.model.ParkingResponsibilityRole;
import org.rutebanken.tiamat.model.TariffZone;
import org.rutebanken.tiamat.model.TopographicPlace;
import org.rutebanken.tiamat.model.VehicleModeEnumeration;
import org.rutebanken.tiamat.model.job.Job;
import org.rutebanken.tiamat.netex.NetexConstants;
import org.rutebanken.tiamat.netex.id.NetexIdHelper;
import org.rutebanken.tiamat.netex.mapping.NetexMapper;
import org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper;
import org.rutebanken.tiamat.netex.mapping.mapper.ParkingMapper;
import org.rutebanken.tiamat.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static jakarta.xml.bind.JAXBContext.newInstance;
import static org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper.EXTERNAL_REF;

/**
 * Stream data objects inside already serialized publication delivery.
 * To be able to export many stop places wihtout keeping them all in memory.
 */
@Component
public class StreamingPublicationDelivery {

    private static final Logger logger = LoggerFactory.getLogger(StreamingPublicationDelivery.class);

    private static final JAXBContext publicationDeliveryContext = createContext(PublicationDeliveryStructure.class);
    private static final ObjectFactory netexObjectFactory = new ObjectFactory();

    private final StopPlaceRepository stopPlaceRepository;
    private final ParkingRepository parkingRepository;
    private final PointOfInterestRepository pointOfInterestRepository;
    private final PointOfInterestClassificationRepository pointOfInterestClassificationRepository;
    private final PublicationDeliveryExporter publicationDeliveryExporter;
    private final TiamatSiteFrameExporter tiamatSiteFrameExporter;
    private final TiamatGeneralFrameExporter tiamatGeneralFrameExporter;
    private final NetexMapper netexMapper;
    private final TariffZoneRepository tariffZoneRepository;
    private final TopographicPlaceRepository topographicPlaceRepository;
    private final GroupOfStopPlacesRepository groupOfStopPlacesRepository;
    private final NeTExValidator neTExValidator = NeTExValidator.getNeTExValidator();
    /**
     * Validate against netex schema using the {@link NeTExValidator}
     * Enabling this for large xml files can lead to high memory consumption and/or massive performance impact.
     */
    private final boolean validateAgainstSchema;

    private final boolean replaceImportedIdPrefix;
    private final String superIdPrefix;

    @Autowired
    public StreamingPublicationDelivery(StopPlaceRepository stopPlaceRepository,
                                        ParkingRepository parkingRepository,
                                        PointOfInterestRepository pointOfInterestRepository,
                                        PointOfInterestClassificationRepository pointOfInterestClassificationRepository,
                                        PublicationDeliveryExporter publicationDeliveryExporter,
                                        TiamatSiteFrameExporter tiamatSiteFrameExporter,
                                        TiamatGeneralFrameExporter tiamatGeneralFrameExporter,
                                        NetexMapper netexMapper,
                                        TariffZoneRepository tariffZoneRepository,
                                        TopographicPlaceRepository topographicPlaceRepository,
                                        GroupOfStopPlacesRepository groupOfStopPlacesRepository,
                                        @Value("${asyncNetexExport.validateAgainstSchema:false}") boolean validateAgainstSchema, @Value("${replace.imported.id.prefix.in.exports:false}")  boolean replaceImportedIdPrefix, @Value("${netex.validPrefix:MOBIITI}")  String superIdPrefix) throws IOException, SAXException {
        this.stopPlaceRepository = stopPlaceRepository;
        this.parkingRepository = parkingRepository;
        this.pointOfInterestRepository = pointOfInterestRepository;
        this.pointOfInterestClassificationRepository = pointOfInterestClassificationRepository;
        this.publicationDeliveryExporter = publicationDeliveryExporter;
        this.tiamatSiteFrameExporter = tiamatSiteFrameExporter;
        this.tiamatGeneralFrameExporter = tiamatGeneralFrameExporter;
        this.netexMapper = netexMapper;
        this.tariffZoneRepository = tariffZoneRepository;
        this.topographicPlaceRepository = topographicPlaceRepository;
        this.groupOfStopPlacesRepository = groupOfStopPlacesRepository;
        this.validateAgainstSchema = validateAgainstSchema;
        this.replaceImportedIdPrefix = replaceImportedIdPrefix;
        this.superIdPrefix = superIdPrefix;
    }

    private static JAXBContext createContext(Class clazz) {
        try {
            JAXBContext jaxbContext = newInstance(clazz);
            logger.info("Created context {}", jaxbContext.getClass());
            return jaxbContext;
        } catch (JAXBException e) {
            String message = "Could not create instance of jaxb context for class " + clazz;
            logger.warn(message, e);
            throw new RuntimeException("Could not create instance of jaxb context for class " + clazz, e);
        }
    }

    private static String documentToString(Document doc) {
        String output = null;
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            Transformer transformer = tf.newTransformer();
            StringWriter writer = new StringWriter();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.transform(new DOMSource(doc), new StreamResult(writer));
            output = writer.getBuffer().toString();
        } catch (Exception e) {
            logger.error("error", e);

            return null;
        }
        return output;
    }

    private static Document stringToDocument(String strXml) {

        Document doc = null;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            StringReader strReader = new StringReader(strXml);
            InputSource is = new InputSource(strReader);
            doc = builder.parse(is);
            doc.setXmlStandalone(false);
        } catch (Exception e) {
            return null;
        }

        return doc;
    }

    public void stream(OutputStream outputStream, Provider provider, LocalDateTime localDateTime, Long exportJobId, boolean exportGeneratedMissingQuayser, Boolean exportExternalIds) throws JAXBException, IOException, SAXException {
        streamForAsyncExportJob(outputStream, provider, localDateTime, exportJobId, exportGeneratedMissingQuayser, exportExternalIds);
    }

    /**
     * Do the last steps at the end of the export
     *
     * @param outputStream
     * @param mappedStopPlaceCount
     * @param mappedParkingCount
     * @param mappedTariffZonesCount
     * @param mappedTopographicPlacesCount
     * @param mappedGroupOfStopPlacesCount
     * @param netexGeneralFrame
     * @param listMembers
     * @param nameNetexStop
     * @throws JAXBException
     * @throws IOException
     * @throws SAXException
     */
    private void completeStreamingProcess(OutputStream outputStream, AtomicInteger mappedStopPlaceCount, AtomicInteger mappedParkingCount, AtomicInteger mappedTariffZonesCount,
                                          AtomicInteger mappedTopographicPlacesCount, AtomicInteger mappedGroupOfStopPlacesCount,
                                          GeneralFrame netexGeneralFrame, List<JAXBElement<? extends EntityStructure>> listMembers, String nameNetexStop) throws JAXBException, IOException, SAXException {


        List<JAXBElement<? extends EntityStructure>> filteredListMembers = filterDuplicates(listMembers);

        logger.info("Duplicates filtered");

        //adding the members to the general Frame
        General_VersionFrameStructure.Members general_VersionFrameStructure = netexObjectFactory.createGeneral_VersionFrameStructureMembers();
        general_VersionFrameStructure.withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(filteredListMembers);
        netexGeneralFrame.withMembers(general_VersionFrameStructure);

        PublicationDeliveryStructure publicationDeliveryStructure = publicationDeliveryExporter.createPublicationDelivery(netexGeneralFrame, StringUtils.isNotEmpty(nameNetexStop) ? nameNetexStop : "MOBIITI", LocalDateTime.now());

        Marshaller marshaller = createMarshaller();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        JAXBElement<PublicationDeliveryStructure> publicationDelivery = netexObjectFactory.createPublicationDelivery(publicationDeliveryStructure);

        logger.info("Start marshalling publication delivery");
        marshaller.marshal(publicationDelivery, byteArrayOutputStream);
        logger.info("marshalling completed. starting last modifications");
        doLastModifications(outputStream, byteArrayOutputStream);

        logger.info("Mapped {} stop places, {} parkings, {} topographic places, {} group of stop places and {} tariff zones to netex",
                mappedStopPlaceCount.get(),
                mappedParkingCount.get(),
                mappedTopographicPlacesCount,
                mappedGroupOfStopPlacesCount,
                mappedTariffZonesCount);
    }

    /**
     * Launch a stream of the object, for netex export launched by user
     *
     * @param outputStream
     * @param provider
     * @param localDateTime
     * @param exportJobId
     * @throws JAXBException
     * @throws IOException
     * @throws SAXException
     */
    public void streamForAsyncExportJob(OutputStream outputStream, Provider provider, LocalDateTime localDateTime, Long exportJobId, boolean exportGeneratedMissingQuayser, Boolean exportExternalIds) throws JAXBException, IOException, SAXException {
        org.rutebanken.tiamat.model.GeneralFrame generalFrame =
                tiamatGeneralFrameExporter.createTiamatGeneralFrame(StringUtils.isNotEmpty(provider.getChouetteInfo().getNameNetexStop()) ? provider.getChouetteInfo().getNameNetexStop() : "MOBI-ITI",
                        localDateTime, TypeEnumeration.STOP_PLACE);

        AtomicInteger mappedStopPlaceCount = new AtomicInteger();
        AtomicInteger mappedParkingCount = new AtomicInteger();
        AtomicInteger mappedTariffZonesCount = new AtomicInteger();
        AtomicInteger mappedTopographicPlacesCount = new AtomicInteger();
        AtomicInteger mappedGroupOfStopPlacesCount = new AtomicInteger();

        //List that will contain all the members in the General Frame
        List<JAXBElement<? extends EntityStructure>> listMembers = new ArrayList<>();

        GeneralFrame netexGeneralFrame = netexMapper.mapToNetexModel(generalFrame);

        stopPlaceRepository.initExportJobTable(provider, exportJobId);
        logger.info("Initialization completed for table job_id_list. jobId :" + exportJobId);

        stopPlaceRepository.addParentStopPlacesToExportJobTable(exportJobId);
        logger.info("Parent stop places has been added successfully");

        int totalNbOfStops = stopPlaceRepository.countStopsInExport(exportJobId);
        logger.info("Total nb of stops to export:" + totalNbOfStops);

        boolean isDataToExport = true;
        int totalStopsProcessed = 0;
        Set<Long> totalIdsToExport = new HashSet<>();

        while (isDataToExport) {

            Set<Long> batchIdsToExport = stopPlaceRepository.getNextBatchToProcess(exportJobId);
            totalIdsToExport = batchIdsToExport.size() > totalIdsToExport.size() ? batchIdsToExport : totalIdsToExport;
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more stops to export");
                isDataToExport = false;
            } else {
                launchBatchExport(batchIdsToExport, mappedStopPlaceCount, listMembers, false, exportGeneratedMissingQuayser, exportExternalIds);
                stopPlaceRepository.deleteProcessedIds(exportJobId, batchIdsToExport);

                totalStopsProcessed = totalStopsProcessed + batchIdsToExport.size();
                logger.info("total stops processed:" + totalStopsProcessed);
            }

        }

        desanitizeKeyValues(listMembers, provider.getChouetteInfo().getNameNetexStop());

        logger.info("Preparing scrollable iterators");
        prepareTopographicPlaces(mappedTopographicPlacesCount, listMembers, exportJobId);

        prepareTariffZones(mappedTariffZonesCount, listMembers, exportJobId, totalIdsToExport, provider.getChouetteInfo().getNameNetexStop());

        completeStreamingProcess(outputStream, mappedStopPlaceCount, mappedParkingCount, mappedTariffZonesCount, mappedTopographicPlacesCount, mappedGroupOfStopPlacesCount, netexGeneralFrame, listMembers, provider.getChouetteInfo().getNameNetexStop());
    }

    /**
     * Launch a stream of the object, for netex export launched by user
     *
     * @param outputStream
     * @param localDateTime
     * @param job
     * @throws JAXBException
     * @throws IOException
     * @throws SAXException
     */
    public void streamParkings(OutputStream outputStream, LocalDateTime localDateTime, Job job) throws JAXBException, IOException, SAXException {
        org.rutebanken.tiamat.model.GeneralFrame generalFrame = tiamatGeneralFrameExporter.createTiamatGeneralFrame("MOBI-ITI", localDateTime, TypeEnumeration.PARKING);

        Long exportJobId = job.getId();

        AtomicInteger mappedParkingCount = new AtomicInteger();

        //List that will contain all the members in the General Frame
        List<JAXBElement<? extends EntityStructure>> listMembers = new ArrayList<>();

        GeneralFrame netexGeneralFrame = netexMapper.mapToNetexModel(generalFrame);


        parkingRepository.initExportJobTable(exportJobId);
        logger.info("Initialization completed for table job_id_list. jobId : {}", exportJobId);

        prepareParkings(mappedParkingCount, listMembers, job);
        logger.info("Parking preparation completed");

        List<JAXBElement<? extends EntityStructure>> filteredListMembers = filterDuplicates(listMembers);
        logger.info("Duplicates filtered");

        //adding the members to the general Frame
        General_VersionFrameStructure.Members generalVersionFrameStructure = netexObjectFactory.createGeneral_VersionFrameStructureMembers();
        generalVersionFrameStructure.withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(filteredListMembers);
        netexGeneralFrame.withMembers(generalVersionFrameStructure);

        PublicationDeliveryStructure publicationDeliveryStructure = publicationDeliveryExporter.createPublicationDelivery(netexGeneralFrame, superIdPrefix, LocalDateTime.now(ZoneOffset.UTC));

        Marshaller marshaller = createMarshaller();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        JAXBElement<PublicationDeliveryStructure> publicationDelivery = netexObjectFactory.createPublicationDelivery(publicationDeliveryStructure);

        logger.info("Start marshalling publication delivery");
        marshaller.marshal(publicationDelivery, byteArrayOutputStream);
        logger.info("marshalling completed. starting last modifications");
        doLastModifications(outputStream, byteArrayOutputStream);

        logger.info("Mapped {} parkings to netex", mappedParkingCount.get());

    }

    /**
     * Read objects and replace sanitized code for : (##3A) by : character
     *
     * @param listMembers
     */
    private void desanitizeKeyValues(List<JAXBElement<? extends EntityStructure>> listMembers, String prefix) {
        for (JAXBElement<? extends EntityStructure> listMember : listMembers) {
            EntityStructure entity = listMember.getValue();
            if (entity instanceof Zone_VersionStructure zone) {

                KeyListStructure keyList = zone.getKeyList();
                if (keyList != null && keyList.getKeyValue() != null) {
                    List<KeyValueStructure> keyValue = keyList.getKeyValue();
                    Iterator<KeyValueStructure> iterator = keyValue.iterator();
                    while (iterator.hasNext()) {
                        KeyValueStructure structure = iterator.next();
                        if (structure != null && ("imported-id".equals(structure.getKey()) || "fare-zone".equals(structure.getKey()) || "external-ref".equals(structure.getKey()))) {
                            structure.setValue(structure.getValue().replace("##3A##", ":"));
                            if (StringUtils.isNotBlank(prefix) && structure.getValue().contains(":") && replaceImportedIdPrefix) {
                                String oldString = structure.getValue().split(":")[0];
                                structure.setValue(structure.getValue().replace(oldString, prefix));
                            }
                        }
                        if (structure != null && StringUtils.isEmpty(structure.getValue())) {
                            iterator.remove();
                        }
                    }
                }
            }
        }
    }

    /**
     * Filter duplicates objects to avoid xsd errors while marshaling the xml file
     *
     * @param originalList The original list that might contain duplicates
     * @return The list without duplicates
     */
    private List<JAXBElement<? extends EntityStructure>> filterDuplicates(List<JAXBElement<? extends EntityStructure>> originalList) {
        List<JAXBElement<? extends EntityStructure>> filteredList = new ArrayList<>();
        Set<String> alreadyProcessedMembers = new HashSet<>();
        for (JAXBElement<? extends EntityStructure> jaxbElement : originalList) {
            String key;

            if (jaxbElement.getValue() instanceof StopPlace sp) {
                key = sp.getId() + "-" + sp.getVersion();
            } else if (jaxbElement.getValue() instanceof Quay quay) {
                key = quay.getId() + "-" + quay.getVersion();
            } else {
                //all other objects are not filtered
                filteredList.add(jaxbElement);
                continue;
            }

            if (!alreadyProcessedMembers.contains(key)) {
                alreadyProcessedMembers.add(key);
                filteredList.add(jaxbElement);
            }
        }
        return filteredList;
    }

    public void streamPOI(Job job, OutputStream outputStream, LocalDateTime localDateTime) throws JAXBException, IOException, SAXException {

        ExportParams exportParams = job.getExportParams();
        Long exportJobId = job.getId();
        org.rutebanken.tiamat.model.SiteFrame siteFrame = tiamatSiteFrameExporter.createTiamatSiteFrame("Site frame " + exportParams);

        AtomicInteger mappedPointOfInterestCount = new AtomicInteger();

        pointOfInterestRepository.initExportJobTable(exportJobId);

        logger.info("Initialization completed for table job_id_list. jobId :" + exportJobId);

        int totalNbOfPoi = pointOfInterestRepository.countPOIInExport(exportJobId);
        logger.info("Total nb of POI to export:" + totalNbOfPoi);

        logger.info("Streaming POI export initiated. Export params: {}", exportParams);
        logger.info("Mapping site frame to netex poi list model");
        org.rutebanken.netex.model.SiteFrame netexSiteFrame = netexMapper.mapToNetexModel(siteFrame);
        // On n'exporte pas les topographicPlaces
        netexSiteFrame.setTopographicPlaces(null);

        boolean isDataToExport = true;
        int totalPoiProcessed = 0;

        List<org.rutebanken.tiamat.model.PointOfInterest> initializedPoi = new ArrayList<>();
        List<org.rutebanken.tiamat.model.PointOfInterestClassification> initializedPoiClassification = new ArrayList<>();

        while (isDataToExport) {
            Set<Long> batchIdsToExport = pointOfInterestRepository.getNextBatchToProcess(exportJobId);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more POI to export");
                isDataToExport = false;
            } else {
                initializedPoi.addAll(pointOfInterestRepository.getPOIInitializedForExport(batchIdsToExport));
                pointOfInterestRepository.deleteProcessedIds(exportJobId, batchIdsToExport);
                totalPoiProcessed += batchIdsToExport.size();
                logger.info("total poi processed:" + totalPoiProcessed);
            }
        }

        pointOfInterestClassificationRepository.initExportJobTable(exportJobId);

        isDataToExport = true;
        int totalPoiClassificationProcessed = 0;

        while (isDataToExport) {
            Set<Long> batchIdsToExport = pointOfInterestClassificationRepository.getNextBatchToProcess(exportJobId);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more POI classification to export");
                isDataToExport = false;
            } else {
                initializedPoiClassification.addAll(pointOfInterestClassificationRepository.getPOIClassificationInitializedForExport(batchIdsToExport));
                pointOfInterestClassificationRepository.deleteProcessedIds(exportJobId, batchIdsToExport);
                totalPoiClassificationProcessed += batchIdsToExport.size();
                logger.info("total poi classification processed:" + totalPoiClassificationProcessed);
            }
        }

        recordOperators(job, initializedPoi);

        logger.info("Preparing scrollable iterators for poi");
        List<PointOfInterest> netexPoiList = initializedPoi.stream()
                .map(netexMapper::mapToNetexModel)
                .distinct()
                .collect(Collectors.toList());

        preparePointsOfInterest(netexSiteFrame, netexPoiList);

        logger.info("Preparing scrollable iterators for poi class");
        List<PointOfInterestClassification> netexPoiClassificationList = initializedPoiClassification.stream()
                .map(netexMapper::mapToNetexModel)
                .distinct()
                .collect(Collectors.toList());

        preparePointsOfInterestClassification(netexSiteFrame, netexPoiClassificationList);

        logger.info("Preparing scrollable iterators for poi classification hierarchies");
        preparePointsOfInterestClassificationHierarchies(netexSiteFrame, initializedPoiClassification);

        logger.info("Publication delivery creation");

        org.rutebanken.tiamat.model.GeneralFrame generalFrame = tiamatGeneralFrameExporter.createTiamatGeneralFrame("MOBI-ITI", localDateTime, TypeEnumeration.POI);
        GeneralFrame netexGeneralFrame = netexMapper.mapToNetexModel(generalFrame);

        // Préparation des organisations POI
        List<JAXBElement<? extends EntityStructure>> listMembers = new ArrayList<>();

        TypeOfFrame typeOfFrame = new TypeOfFrame();
        MultilingualString name = new MultilingualString();
        name.withValue(NetexConstants.NETEX_POI_TOF_NAME);
        MultilingualString description = new MultilingualString();
        description.withValue(NetexConstants.NETEX_POI_TOF_DESCRIPTION);
        typeOfFrame.withId(NetexConstants.NETEX_POI_TOF_ID)
                .withVersion(NetexConstants.NETEX_POI_TOF_VERSION)
                .withName(name)
                .withDescription(description);

        JAXBElement<TypeOfFrame> typeOfFrameElement = netexObjectFactory.createTypeOfFrame(typeOfFrame);
        listMembers.add(typeOfFrameElement);

        prepareGeneralOrganisationForPointsOfInterest(mappedPointOfInterestCount, listMembers, netexSiteFrame, exportJobId);
        logger.info("Point of interest preparation completed");

        List<JAXBElement<? extends EntityStructure>> filteredListMembers = filterDuplicates(listMembers);
        logger.info("Duplicates filtered");

        // Ajout des membres au general Frame
        General_VersionFrameStructure.Members general_VersionFrameStructure = netexObjectFactory.createGeneral_VersionFrameStructureMembers();
        general_VersionFrameStructure.withGeneralFrameMemberOrDataManagedObjectOrEntity_Entity(filteredListMembers);
        netexGeneralFrame.withMembers(general_VersionFrameStructure);

        PublicationDeliveryStructure publicationDeliveryStructureSiteFrame = publicationDeliveryExporter.createPublicationDelivery(netexSiteFrame);
        PublicationDeliveryStructure publicationDeliveryStructureGeneralFrame = publicationDeliveryExporter.createPublicationDelivery(netexGeneralFrame, "idSite", LocalDateTime.now());

        ByteArrayOutputStream byteArrayOutputStream = combineAndMarshalPoiFrames(publicationDeliveryStructureSiteFrame, publicationDeliveryStructureGeneralFrame);

        doLastModifications(outputStream, byteArrayOutputStream);

        logger.info("Mapped {} points of interest to netexPoiList", mappedPointOfInterestCount);
    }

    private void recordOperators(Job job, List<org.rutebanken.tiamat.model.PointOfInterest> initializedPoi) {

        Set<String> operators = initializedPoi.stream()
                .map(org.rutebanken.tiamat.model.PointOfInterest::getOperator)
                .collect(Collectors.toSet());

        job.setOperators(operators);
    }

    @NotNull
    private ByteArrayOutputStream combineAndMarshalPoiFrames(PublicationDeliveryStructure publicationDeliveryStructureSiteFrame, PublicationDeliveryStructure publicationDeliveryStructureGeneralFrame) throws JAXBException, IOException, SAXException {
        // Ajout de la deuxième structure à la suite de la première
        if (publicationDeliveryStructureGeneralFrame.getDataObjects() == null) {
            publicationDeliveryStructureGeneralFrame.setDataObjects(new PublicationDeliveryStructure.DataObjects());
        }

        if (publicationDeliveryStructureSiteFrame.getDataObjects() == null) {
            publicationDeliveryStructureSiteFrame.setDataObjects(new PublicationDeliveryStructure.DataObjects());
        }

        // Combinaison des frames en s'assurant qu'il n'y a pas de duplications
        List<JAXBElement<? extends Common_VersionFrameStructure>> combinedFrames = new ArrayList<>(publicationDeliveryStructureGeneralFrame.getDataObjects().getCompositeFrameOrCommonFrame());
        combinedFrames.addAll(publicationDeliveryStructureSiteFrame.getDataObjects().getCompositeFrameOrCommonFrame());

        // Utiliser un Set pour vérifier les duplications et maintenir l'ordre
        Set<String> seenIds = new HashSet<>();
        List<JAXBElement<? extends Common_VersionFrameStructure>> uniqueFrames = combinedFrames.stream()
                .filter(frame -> seenIds.add(frame.getValue().getId())) // Ajoute uniquement si l'identifiant n'est pas déjà présent
                .collect(Collectors.toList());

        publicationDeliveryStructureSiteFrame.getDataObjects().getCompositeFrameOrCommonFrame().clear();
        publicationDeliveryStructureSiteFrame.getDataObjects().getCompositeFrameOrCommonFrame().addAll(uniqueFrames);

        Marshaller marshaller = createMarshaller();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        JAXBElement<PublicationDeliveryStructure> publicationDelivery = netexObjectFactory.createPublicationDelivery(publicationDeliveryStructureSiteFrame);

        logger.info("Start marshalling publication delivery");
        marshaller.marshal(publicationDelivery, byteArrayOutputStream);
        return byteArrayOutputStream;
    }

    /**
     * Moche Workaround : les ns sont générés bizarrement
     *
     * @param outputStreamOut
     * @param byteArrayOutputIn
     * @throws Exception
     */
    // TODO: okina 07/11/19
    private void doLastModifications(OutputStream outputStreamOut, OutputStream byteArrayOutputIn) {
        String s = null;
        s = ((ByteArrayOutputStream) byteArrayOutputIn).toString(StandardCharsets.UTF_8);
        s = s.replace("ns2:pos", "gml:pos");
        s = s.replace("ns2:Polygon ns2:id", "gml:Polygon gml:id");
        s = s.replace("/ns2:Polygon", "/gml:Polygon");
        s = s.replace("ns2:exterior", "gml:exterior");
        s = s.replace("ns2:LinearRing", "gml:LinearRing");
        s = s.replace("ns3:", "siri:");

        Document document = stringToDocument(s);
        Node item = document.getElementsByTagName("PublicationDelivery").item(0);
        Element element = (Element) item;
        element.removeAttribute("xmlns:ns2");
        element.removeAttribute("xmlns:ns3");
        element.removeAttribute("xmlns:xsi");
        element.removeAttribute("xsi:schemaLocation");

        element.setAttribute("xmlns:xsd", "http://www.w3.org/2001/XMLSchema");
        element.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
        element.setAttribute("xmlns:ifopt", "http://www.ifopt.org.uk/ifopt");
        element.setAttribute("xmlns:siri", "http://www.siri.org.uk/siri");
        element.setAttribute("xmlns:acbs", "http://www.ifopt.org.uk/acsb");
        element.setAttribute("xmlns:gml", "http://www.opengis.net/gml/3.2");

        String nv = element.getElementsByTagName("PublicationTimestamp").item(0).getChildNodes().item(0).getNodeValue();
        element.getElementsByTagName("PublicationTimestamp").item(0).getChildNodes().item(0).setNodeValue(nv + "Z");

        try {
            outputStreamOut.write(documentToString(document).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            // SWALLOW
        }
    }

    public void prepareGeneralOrganisationForPointsOfInterest(AtomicInteger mappedPointOfInterestCount, List<JAXBElement<? extends EntityStructure>> listMembers, SiteFrame netexSiteFrame, Long exportJobId) {
        Iterator<org.rutebanken.tiamat.model.PointOfInterest> pointOfInterestIterator;

        if (exportJobId == null) {
            List<org.rutebanken.tiamat.model.PointOfInterest> pointOfInterestList = pointOfInterestRepository.getPOIInitializedForExport(pointOfInterestRepository.scrollPointsOfInterest());
            pointOfInterestIterator = pointOfInterestList.iterator();
        } else {
            pointOfInterestIterator = getIteratorForPointOfInterestManualExport(exportJobId);
        }

        Long pointOfInterestCount = pointOfInterestRepository.countResult();
        if (pointOfInterestCount > 0) {
            logger.info("Point of interest count is {}, will create point of interest in publication delivery", pointOfInterestCount);
            mappedPointOfInterestCount.set(Math.toIntExact(pointOfInterestCount));

            Set<String> seenIds = new HashSet<>();

            while (pointOfInterestIterator.hasNext()) {
                org.rutebanken.tiamat.model.PointOfInterest tp = pointOfInterestIterator.next();
                PointOfInterest np = netexMapper.getFacade().map(tp, PointOfInterest.class);

                // Ajout d'une vérification pour les identifiants dupliqués
                if (!seenIds.add(np.getId())) {
                    continue; // Ignore si l'identifiant est déjà présent
                }

                // Supprime le PointOfInterest actuel de listMembers
                listMembers.removeIf(element ->
                        element.getValue() instanceof PointOfInterest &&
                                (element.getValue()).getId().equals(np.getId())
                );

                String organisationId = this.superIdPrefix + ":Organisation:" + UUID.randomUUID();
                String responsabilitySetId = this.superIdPrefix + ":ResponsibilitySet:" + UUID.randomUUID();
                String responsibilityRoleAssignmentId = this.superIdPrefix + ":ResponsibilityRoleAssignment:" + UUID.randomUUID();
                GeneralOrganisation generalOrganisation = new GeneralOrganisation();
                generalOrganisation.setId(organisationId);
                generalOrganisation.setVersion("any");
                generalOrganisation.getOrganisationType().add(OrganisationTypeEnumeration.OTHER);
                if (StringUtils.isNotEmpty(tp.getOperator())) {
                    generalOrganisation.setName(new MultilingualString().withValue(tp.getOperator()));
                }
                listMembers.add(netexObjectFactory.createGeneralOrganisation(generalOrganisation));

                OrganisationRefStructure organisationRefStructure = new OrganisationRefStructure();
                organisationRefStructure.setRef(organisationId);

                ResponsibilityRoleAssignment_VersionedChildStructure responsibilityRoleAssignment = new ResponsibilityRoleAssignment_VersionedChildStructure();
                responsibilityRoleAssignment.setId(responsibilityRoleAssignmentId);
                responsibilityRoleAssignment.setVersion("any");
                responsibilityRoleAssignment.setResponsibleOrganisationRef(organisationRefStructure);
                responsibilityRoleAssignment.getStakeholderRoleType().add(StakeholderRoleTypeEnumeration.ENTITY_LEGAL_OWNERSHIP);

                ResponsibilityRoleAssignments_RelStructure responsibilityRoleAssignmentsRelStructure = new ResponsibilityRoleAssignments_RelStructure();
                responsibilityRoleAssignmentsRelStructure.getResponsibilityRoleAssignment().add(responsibilityRoleAssignment);

                ResponsibilitySet responsibilitySet = new ResponsibilitySet();
                responsibilitySet.setId(responsabilitySetId);
                responsibilitySet.setVersion("any");
                responsibilitySet.setRoles(responsibilityRoleAssignmentsRelStructure);
                listMembers.add(netexObjectFactory.createResponsibilitySet(responsibilitySet));

                np.setResponsibilitySetRef(responsibilitySet.getId());

                // Mise à jour des PointsOfInterest dans netexSiteFrame
                netexSiteFrame.getPointsOfInterest().getPointOfInterest().forEach(poi -> {
                    if (poi.getId().equals(np.getId())) {
                        poi.setResponsibilitySetRef(responsibilitySet.getId());
                    }
                });
            }
        } else {
            logger.info("No point of interests to export");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void prepareParkings(AtomicInteger mappedParkingCount, List<JAXBElement<? extends EntityStructure>> listMembers, Job job) {
        Iterator<org.rutebanken.tiamat.model.Parking> parkingResultsIterator;
        Long exportJobId = job.getId();

        if (exportJobId == null) {
            List<org.rutebanken.tiamat.model.Parking> parkingList = parkingRepository.getParkingsInitializedForExport(parkingRepository.scrollParkings());
            parkingResultsIterator = parkingList.iterator();
        } else {
            parkingResultsIterator = getIteratorForParkingManualExport(exportJobId);
        }

        TypeOfFrame typeOfFrame = new TypeOfFrame();
        MultilingualString name = new MultilingualString();
        name.withValue(NetexConstants.NETEX_PARKING_TOF_NAME);
        MultilingualString description = new MultilingualString();
        description.withValue(NetexConstants.NETEX_PARKING_TOF_DESCRIPTION);
        typeOfFrame.withId(NetexConstants.NETEX_PARKING_TOF_ID)
                .withVersion(NetexConstants.NETEX_PARKING_TOF_VERSION)
                .withName(name)
                .withDescription(description);
        listMembers.add(netexObjectFactory.createTypeOfFrame(typeOfFrame));
        Map<String, JAXBElement<TransportTypeRefStructure>> refToTransportTypeRef = new HashMap<>();
        Map<String, JAXBElement<TransportType>> refToTransportType = new HashMap<>();
        Map<String, TypeOfPaymentMethodRef> refToTypeOfPaymentMethodRef = new HashMap<>();
        Map<String, JAXBElement<TypeOfPaymentMethod>> refToTypeOfPaymentMethod = new HashMap<>();

        // ExportParams could be used for parkingExportMode.
        int parkingsCount = parkingRepository.countResult();
        Set<String> organisationIds = new HashSet<>();
        Set<String> responsibilitySetIds = new HashSet<>();
        Set<String> typeOfResponsibilityRoleIds = new HashSet<>();
        Map<String, ZoneRefStructure> exportedParkingRefByRef = new HashMap<>();
        Map<String, String> typeOfParkingNames = new LinkedHashMap<>();
        if (parkingsCount > 0) {
            // Only set parkings if they will exist during marshalling.
            logger.info("Parking count is {}, will create parking in publication delivery", parkingsCount);
            mappedParkingCount.set(parkingsCount);
            Set<String> operators = new HashSet<>();

            while (parkingResultsIterator.hasNext()) {
                org.rutebanken.tiamat.model.Parking tp = parkingResultsIterator.next();
                if (StringUtils.isNotBlank(tp.getOperator())){
                    operators.add(tp.getOperator());
                }
                Parking np = netexMapper.getFacade().map(tp, Parking.class);
                exportResponsibilities(tp, np, listMembers, organisationIds, responsibilitySetIds, typeOfResponsibilityRoleIds);
                exportParentParkingRef(tp, np, exportedParkingRefByRef);
                translateTransportTypeRefs(tp, np);
                org.rutebanken.tiamat.model.Organisation organisation = tp.getOrganisation();
                if (organisation != null) {
                    String organisationId = organisation.getNetexId();
                    GeneralOrganisation generalOrganisation = new GeneralOrganisation();
                    generalOrganisation.setId(organisationId);
                    generalOrganisation.setVersion("any");
                    generalOrganisation.setName(new MultilingualString().withValue(organisation.getName()));
                    generalOrganisation.setShortName(new MultilingualString().withValue(organisation.getShortName()));
                    ContactStructure contactStructure = new ContactStructure();
                    contactStructure.setEmail(organisation.getEmail());
                    contactStructure.setPhone(organisation.getPhoneNumber());
                    contactStructure.setUrl(organisation.getOrganisationUrl());

                    generalOrganisation.setContactDetails(contactStructure);
                    generalOrganisation.getOrganisationType().add(OrganisationTypeEnumeration.OPERATOR);

                    if (!organisationIds.contains(organisationId)) {
                        organisationIds.add(organisationId);
                        listMembers.add(netexObjectFactory.createGeneralOrganisation(generalOrganisation));
                    }

                    if (np.getOrganisationRef() == null) {
                        np.setOrganisationRef(netexObjectFactory.createOrganisationRef(
                                new OrganisationRefStructure().withRef(organisationId).withVersion("any")));
                    }
                    if (np.getLocale() == null) {
                        LocaleStructure value = new LocaleStructure();
                        value.setTimeZone(organisation.getTimezone());
                        value.setDefaultLanguage(organisation.getLanguage());
                        np.withLocale(value);
                    }
                    completeParkingUrl(np, organisation);
                    if (StringUtils.isBlank(np.getBookingUrl())) {
                        np.setBookingUrl(organisation.getPurchaseUrl());
                    }
                    if (NetexIdHelper.PARKING_ID_PATTERN.matcher(tp.getNetexId()).matches()) {
                        np.setId(tp.getNetexId());
                    } else if (tp.getInsee() != null) {
                        np.setId("FR:" + tp.getInsee() + ":Parking:" + toGbfsParkingLocalId(tp) + ":LOC");
                    }
                }
                if (CollectionUtils.isNotEmpty(tp.getTransportTypes())) {
                    TransportTypeRefs_RelStructure transportTypeRefs = netexObjectFactory.createTransportTypeRefs_RelStructure();
                    for (var transportType : tp.getTransportTypes()) {
                        if (isReferenceOnly(transportType)) {
                            transportTypeRefs.getTransportTypeRef().add(netexObjectFactory.createTransportTypeRef(
                                    netexObjectFactory.createTransportTypeRefStructure()
                                            .withRef(transportType.getNetexId())
                                            .withVersionRef("any")));
                            continue;
                        }
                        refToTransportType.computeIfAbsent(transportType.getNetexId(), (k) ->
                                netexObjectFactory.createTransportType(netexMapper.mapToNetexModel(transportType)));
                        var ttrs = refToTransportTypeRef.computeIfAbsent(transportType.getNetexId(), (k) ->
                                netexObjectFactory.createTransportTypeRef(
                                        netexObjectFactory.createTransportTypeRefStructure()
                                                .withRef(k)
                                                .withVersion(Long.toString(transportType.getVersion())))
                        );
                        transportTypeRefs.getTransportTypeRef().add(ttrs);
                    }
                    np.setVehicleTypes(transportTypeRefs);
                }
                if (CollectionUtils.isNotEmpty(tp.getTypeOfPaymentMethods())) {
                    var topmRefs = netexObjectFactory.createTypeOfPaymentMethodRefs_RelStructure();
                    for (var topm : tp.getTypeOfPaymentMethods()) {
                        if (topm.getName() == null && topm.getPaymentMethod() == null) {
                            topmRefs.getTypeOfPaymentMethodRef().add(netexObjectFactory.createTypeOfPaymentMethodRef()
                                    .withRef(topm.getNetexId())
                                    .withVersionRef("any"));
                            continue;
                        }
                        refToTypeOfPaymentMethod.computeIfAbsent(topm.getNetexId(), (k) ->
                                netexObjectFactory.createTypeOfPaymentMethod(netexMapper.mapToNetexModel(topm)));
                        var ttrs = refToTypeOfPaymentMethodRef.computeIfAbsent(topm.getNetexId(), (k) ->
                                netexObjectFactory.createTypeOfPaymentMethodRef()
                                        .withRef(k)
                                        .withVersion(Long.toString(topm.getVersion()))
                        );
                        topmRefs.getTypeOfPaymentMethodRef().add(ttrs);
                    }
                    np.setTypesOfPaymentMethod(topmRefs);
                }
                if (StringUtils.isNotBlank(tp.getParkingTypeRef())) {
                    typeOfParkingNames.putIfAbsent(tp.getParkingTypeRef(), tp.getTypeOfParkingName());
                }
                listMembers.add(netexObjectFactory.createParking(np));
            }

            job.setOperators(operators);
            typeOfParkingNames.forEach((ref, importedName) -> {
                String typeOfParkingName = importedName != null ? importedName : CSV_TYPE_OF_PARKING_NAMES.get(ref);
                TypeOfParking typeOfParking = new TypeOfParking().withId(ref).withVersion("any");
                if (typeOfParkingName != null) {
                    typeOfParking.withName(new MultilingualString().withValue(typeOfParkingName));
                }
                listMembers.add(netexObjectFactory.createTypeOfParking(typeOfParking));
            });

            if (!refToTransportType.isEmpty()) {
                listMembers.addAll(refToTransportType.values());
            }

            if (!refToTypeOfPaymentMethod.isEmpty()) {
                listMembers.addAll(refToTypeOfPaymentMethod.values());
            }

            logger.info("Adding {} typesOfParking in generalFrame", typeOfParkingNames.size());
        } else {
            logger.info("No parkings to export");
        }
    }

    /**
     * Local part of the exported id of a GBFS parking : the GBFS station id (imported-id), ':' being escaped.
     * Falls back on the legacy netex id (PREFIX:PARKING:stationId) when the imported-id is missing.
     */
    private String toGbfsParkingLocalId(org.rutebanken.tiamat.model.Parking tp) {
        return Optional.ofNullable(tp.getKeyValues().get(NetexIdMapper.ORIGINAL_ID_KEY)).stream()
                .flatMap(value -> value.getItems().stream())
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .map(originalId -> originalId.replace(":", "##3A##"))
                .orElseGet(() -> tp.getNetexId().replace(this.superIdPrefix + ":PARKING:", ""));
    }

    private static final Map<String, String> CSV_TYPE_OF_PARKING_NAMES = Map.of(
            "BikeParking", "Bike Parking",
            "SecureBikeParking", "Secure Bike Parking",
            "IndividualBox", "Individual Box");

    private static boolean isReferenceOnly(org.rutebanken.tiamat.model.TransportType transportType) {
        return transportType.getName() == null && transportType.getDescription() == null && transportType.getTransportMode() == null;
    }

    private void completeParkingUrl(Parking np, org.rutebanken.tiamat.model.Organisation organisation) {
        if (np.getPaymentByMobile() == null) {
            Stream.of(organisation.getAndroidStoreUri(), organisation.getAndroidDiscoveryUri(),
                            organisation.getIosStoreUri(), organisation.getIosDiscoveryUri())
                    .filter(StringUtils::isNotBlank)
                    .findFirst()
                    .ifPresent(uri -> np.setPaymentByMobile(new PaymentByMobileStructure().withPaymentAppDownloadUrl(uri)));
        }
    }

    private void exportResponsibilities(org.rutebanken.tiamat.model.Parking tp, Parking np,
                                        List<JAXBElement<? extends EntityStructure>> listMembers,
                                        Set<String> organisationIds, Set<String> responsibilitySetIds,
                                        Set<String> typeOfResponsibilityRoleIds) {
        if (!tp.getResponsibilityRoles().isEmpty()) {
            exportResponsibilityRoles(tp, np, listMembers, organisationIds, responsibilitySetIds, typeOfResponsibilityRoleIds);
            return;
        }
        String ownerSiret = StringUtils.trimToNull(tp.getSiret());
        String operatorSiret = StringUtils.trimToNull(tp.getOperatorSiret());
        if (ownerSiret == null && operatorSiret == null) {
            return;
        }

        String ownerName = tp.getOwnerName();
        String ownerType = tp.getOwnerOrganisationType();
        if (ownerSiret != null && ownerName == null && ownerType == null && operatorSiret == null) {
            ownerName = tp.getOperator();
        }

        ResponsibilityRoleAssignments_RelStructure roles = new ResponsibilityRoleAssignments_RelStructure();
        List<String> responsibilitySetIdParts = new ArrayList<>();
        if (ownerSiret != null) {
            String ownerId = exportOrganisation(ownerSiret, ownerName, ownerType, listMembers, organisationIds);
            roles.getResponsibilityRoleAssignment().add(roleAssignment(ownerId, StakeholderRoleTypeEnumeration.ENTITY_LEGAL_OWNERSHIP));
            responsibilitySetIdParts.add(ownerSiret);
        }
        if (operatorSiret != null) {
            String operatorId = exportOrganisation(operatorSiret, tp.getOperator(), tp.getOperatorOrganisationType(), listMembers, organisationIds);
            roles.getResponsibilityRoleAssignment().add(roleAssignment(operatorId, StakeholderRoleTypeEnumeration.OPERATION));
            responsibilitySetIdParts.add("OP" + operatorSiret);
            np.setOrganisationRef(netexObjectFactory.createOrganisationRef(
                    new OrganisationRefStructure().withRef(operatorId).withVersion("any")));
        }

        String responsibilitySetId = superIdPrefix + ":ResponsibilitySet:" + String.join("_", responsibilitySetIdParts);
        if (responsibilitySetIds.add(responsibilitySetId)) {
            roles.getResponsibilityRoleAssignment().forEach(role -> role.setId(
                    superIdPrefix + ":ResponsibilityRoleAssignment:" + String.join("_", responsibilitySetIdParts) + "_"
                            + role.getStakeholderRoleType().getFirst().value()));
            listMembers.add(netexObjectFactory.createResponsibilitySet(new ResponsibilitySet()
                    .withId(responsibilitySetId)
                    .withVersion("any")
                    .withRoles(roles)));
        }
        np.setResponsibilitySetRef(responsibilitySetId);
    }

    private void exportResponsibilityRoles(org.rutebanken.tiamat.model.Parking tp, Parking np,
                                           List<JAXBElement<? extends EntityStructure>> listMembers,
                                           Set<String> organisationIds, Set<String> responsibilitySetIds,
                                           Set<String> typeOfResponsibilityRoleIds) {
        ResponsibilityRoleAssignments_RelStructure roles = new ResponsibilityRoleAssignments_RelStructure();
        List<String> signature = new ArrayList<>();
        for (ParkingResponsibilityRole role : tp.getResponsibilityRoles()) {
            OrganisationRefStructure organisationRef = exportRoleOrganisation(role, listMembers, organisationIds);
            if (Boolean.TRUE.equals(role.getOperatorRef()) && organisationRef != null) {
                np.setOrganisationRef(netexObjectFactory.createOrganisationRef(organisationRef));
            }
            if (!Boolean.TRUE.equals(role.getResponsibilitySetRole())) {
                continue;
            }
            ResponsibilityRoleAssignment_VersionedChildStructure roleAssignment = new ResponsibilityRoleAssignment_VersionedChildStructure();
            roleAssignment.setVersion("any");
            splitValues(role.getStakeholderRoleTypes()).forEach(value -> roleAssignment.getStakeholderRoleType().add(StakeholderRoleTypeEnumeration.fromValue(value)));
            splitValues(role.getDataRoleTypes()).forEach(value -> roleAssignment.getDataRoleType().add(DataRoleTypeEnumeration.fromValue(value)));
            if (role.getRoleDescription() != null) {
                roleAssignment.setDescription(new MultilingualString().withValue(role.getRoleDescription()));
            }
            if (role.getTypeOfResponsibilityRoleRef() != null) {
                roleAssignment.setTypeOfResponsibilityRoleRef(exportTypeOfResponsibilityRole(role, listMembers, typeOfResponsibilityRoleIds));
            }
            roleAssignment.setResponsibleOrganisationRef(organisationRef);
            roles.getResponsibilityRoleAssignment().add(roleAssignment);
            signature.add(role.getStakeholderRoleTypes() + "|" + role.getDataRoleTypes() + "|" + role.getTypeOfResponsibilityRoleRef()
                    + "|" + role.getRoleDescription() + "|" + (organisationRef != null ? organisationRef.getRef() : null));
        }
        if (roles.getResponsibilityRoleAssignment().isEmpty()) {
            return;
        }
        String responsibilitySetLocalId = UUID.nameUUIDFromBytes(String.join("#", signature).getBytes(StandardCharsets.UTF_8)).toString();
        String responsibilitySetId = superIdPrefix + ":ResponsibilitySet:" + responsibilitySetLocalId;
        if (responsibilitySetIds.add(responsibilitySetId)) {
            for (int i = 0; i < roles.getResponsibilityRoleAssignment().size(); i++) {
                roles.getResponsibilityRoleAssignment().get(i)
                        .setId(superIdPrefix + ":ResponsibilityRoleAssignment:" + responsibilitySetLocalId + "-" + (i + 1));
            }
            listMembers.add(netexObjectFactory.createResponsibilitySet(new ResponsibilitySet()
                    .withId(responsibilitySetId)
                    .withVersion("any")
                    .withRoles(roles)));
        }
        np.setResponsibilitySetRef(responsibilitySetId);
    }

    private TypeOfResponsibilityRoleRefStructure exportTypeOfResponsibilityRole(ParkingResponsibilityRole role,
                                                                              List<JAXBElement<? extends EntityStructure>> listMembers,
                                                                              Set<String> exportedTypesOfResponsibilityRole) {
        String typeId = role.getTypeOfResponsibilityRoleRef();
        if (!Boolean.FALSE.equals(role.getTypeOfResponsibilityRoleExternal())) {
            TypeOfResponsibilityRoleRefStructure externalRef = new TypeOfResponsibilityRoleRefStructure().withRef(typeId);
            return Boolean.TRUE.equals(role.getTypeOfResponsibilityRoleExternal()) ? externalRef.withVersionRef("any") : externalRef;
        }
        if (exportedTypesOfResponsibilityRole.add(typeId)) {
            TypeOfResponsibilityRole typeOfResponsibilityRole = new TypeOfResponsibilityRole().withId(typeId).withVersion("any");
            if (role.getTypeOfResponsibilityRoleName() != null) {
                typeOfResponsibilityRole.setName(new MultilingualString().withValue(role.getTypeOfResponsibilityRoleName()));
            }
            if (role.getTypeOfResponsibilityRoleShortName() != null) {
                typeOfResponsibilityRole.setShortName(new MultilingualString().withValue(role.getTypeOfResponsibilityRoleShortName()));
            }
            if (role.getTypeOfResponsibilityRoleDescription() != null) {
                typeOfResponsibilityRole.setDescription(new MultilingualString().withValue(role.getTypeOfResponsibilityRoleDescription()));
            }
            if (role.getTypeOfResponsibilityRolePrivateCode() != null) {
                typeOfResponsibilityRole.setPrivateCode(new PrivateCodeStructure().withValue(role.getTypeOfResponsibilityRolePrivateCode()));
            }
            listMembers.add(netexObjectFactory.createTypeOfResponsibilityRole(typeOfResponsibilityRole));
        }
        return new TypeOfResponsibilityRoleRefStructure().withRef(typeId).withVersion("any");
    }

    private OrganisationRefStructure exportRoleOrganisation(ParkingResponsibilityRole role,
                                                            List<JAXBElement<? extends EntityStructure>> listMembers,
                                                            Set<String> organisationIds) {
        if (role.getOrganisationImportedId() == null) {
            return null;
        }
        if (role.getCompanyNumber() == null) {
            OrganisationRefStructure externalRef = new OrganisationRefStructure().withRef(role.getOrganisationImportedId());
            return Boolean.TRUE.equals(role.getOrganisationExternal()) ? externalRef.withVersionRef("any") : externalRef;
        }
        String organisationId = superIdPrefix + ":Organisation:" + role.getCompanyNumber();
        if (organisationIds.add(organisationId)) {
            Organisation_VersionStructure organisation = switch (StringUtils.defaultString(role.getOrganisationNetexClass())) {
                case "Authority" -> new Authority();
                case "Operator" -> new Operator();
                default -> new GeneralOrganisation();
            };
            organisation.setId(organisationId);
            organisation.setVersion("any");
            organisation.setCompanyNumber(role.getCompanyNumber());
            if (role.getOrganisationName() != null) {
                organisation.setName(new MultilingualString().withValue(role.getOrganisationName()));
            }
            if (role.getOrganisationShortName() != null) {
                organisation.setShortName(new MultilingualString().withValue(role.getOrganisationShortName()));
            }
            if (role.getOrganisationLegalName() != null) {
                organisation.setLegalName(new MultilingualString().withValue(role.getOrganisationLegalName()));
            }
            if (Stream.of(role.getContactPerson(), role.getEmail(), role.getPhone(), role.getFax(), role.getUrl(), role.getFurtherDetails())
                    .anyMatch(Objects::nonNull)) {
                ContactStructure contact = new ContactStructure()
                        .withEmail(role.getEmail())
                        .withPhone(role.getPhone())
                        .withFax(role.getFax())
                        .withUrl(role.getUrl());
                if (role.getContactPerson() != null) {
                    contact.setContactPerson(new MultilingualString().withValue(role.getContactPerson()));
                }
                if (role.getFurtherDetails() != null) {
                    contact.setFurtherDetails(new MultilingualString().withValue(role.getFurtherDetails()));
                }
                organisation.setContactDetails(contact);
            }
            splitValues(role.getOrganisationTypes()).forEach(value -> organisation.getOrganisationType().add(OrganisationTypeEnumeration.fromValue(value)));
            listMembers.add(switch (organisation) {
                case Authority authority -> netexObjectFactory.createAuthority(authority);
                case Operator operator -> netexObjectFactory.createOperator(operator);
                default -> netexObjectFactory.createGeneralOrganisation((GeneralOrganisation) organisation);
            });
        }
        return new OrganisationRefStructure().withRef(organisationId).withVersion("any");
    }

    private static List<String> splitValues(String values) {
        return StringUtils.isBlank(values) ? List.of() : List.of(values.trim().split("\\s+"));
    }

    private String exportOrganisation(String siret, String name, String organisationType,
                                      List<JAXBElement<? extends EntityStructure>> listMembers, Set<String> organisationIds) {
        String organisationId = superIdPrefix + ":Organisation:" + siret;
        if (organisationIds.add(organisationId)) {
            GeneralOrganisation generalOrganisation = new GeneralOrganisation();
            generalOrganisation.setId(organisationId);
            generalOrganisation.setVersion("any");
            generalOrganisation.setCompanyNumber(siret);
            if (StringUtils.isNotBlank(name)) {
                generalOrganisation.setName(new MultilingualString().withValue(name));
            }
            generalOrganisation.getOrganisationType().add(organisationType != null ?
                    OrganisationTypeEnumeration.fromValue(organisationType) : OrganisationTypeEnumeration.OTHER);
            listMembers.add(netexObjectFactory.createGeneralOrganisation(generalOrganisation));
        }
        return organisationId;
    }

    private static ResponsibilityRoleAssignment_VersionedChildStructure roleAssignment(String organisationId, StakeholderRoleTypeEnumeration role) {
        ResponsibilityRoleAssignment_VersionedChildStructure roleAssignment = new ResponsibilityRoleAssignment_VersionedChildStructure();
        roleAssignment.setVersion("any");
        roleAssignment.setResponsibleOrganisationRef(new OrganisationRefStructure().withRef(organisationId).withVersion("any"));
        roleAssignment.getStakeholderRoleType().add(role);
        return roleAssignment;
    }

    private void exportParentParkingRef(org.rutebanken.tiamat.model.Parking tp, Parking np, Map<String, ZoneRefStructure> exportedParkingRefByRef) {
        String parentRef = tp.getParentParkingRef();
        if (StringUtils.isBlank(parentRef)) {
            return;
        }
        ZoneRefStructure exportedParentRef = exportedParkingRefByRef.computeIfAbsent(parentRef, ref -> {
            String parentNetexId = parkingRepository.findFirstByKeyValues(NetexIdMapper.ORIGINAL_ID_KEY, Set.of(ref));
            org.rutebanken.tiamat.model.Parking parent = parkingRepository.findFirstByNetexIdOrderByVersionDesc(parentNetexId != null ? parentNetexId : ref);
            return parent != null ?
                    new ZoneRefStructure().withRef(ParkingMapper.toNetexParkingId(parent)).withVersion(String.valueOf(parent.getVersion())) :
                    new ZoneRefStructure().withRef(ref);
        });
        np.setParentZoneRef(new ZoneRefStructure().withRef(exportedParentRef.getRef()).withVersion(exportedParentRef.getVersion()));
    }

    private void translateTransportTypeRefs(org.rutebanken.tiamat.model.Parking tp, Parking np) {
        Map<String, org.rutebanken.tiamat.model.TransportType> transportTypeByRef = new HashMap<>();
        CollectionUtils.emptyIfNull(tp.getTransportTypes()).forEach(transportType -> {
            transportTypeByRef.put(transportType.getNetexId(), transportType);
            transportType.getOriginalIds().forEach(originalId -> transportTypeByRef.put(originalId, transportType));
        });
        List<org.rutebanken.netex.model.ParkingProperties> parkingProperties = new ArrayList<>();
        if (np.getParkingProperties() != null) {
            parkingProperties.addAll(np.getParkingProperties().getParkingProperties());
        }
        if (np.getParkingAreas() != null) {
            np.getParkingAreas().getParkingAreaRefOrParkingArea_().stream()
                    .map(JAXBElement::getValue)
                    .filter(ParkingArea_VersionStructure.class::isInstance)
                    .flatMap(area -> ((ParkingArea_VersionStructure) area).getRest().stream())
                    .map(JAXBElement::getValue)
                    .filter(ParkingProperties_RelStructure.class::isInstance)
                    .forEach(rel -> parkingProperties.addAll(((ParkingProperties_RelStructure) rel).getParkingProperties()));
        }
        for (var properties : parkingProperties) {
            if (properties.getVehicleTypes() != null) {
                properties.getVehicleTypes().getTransportTypeRef().forEach(ref ->
                        translateRef(ref.getValue(), transportTypeByRef));
            }
            if (properties.getSpaces() != null) {
                properties.getSpaces().getParkingCapacityRefOrParkingCapacity().stream()
                        .filter(ParkingCapacity.class::isInstance)
                        .map(ParkingCapacity.class::cast)
                        .filter(capacity -> capacity.getTransportTypeRef() != null)
                        .forEach(capacity -> translateRef(capacity.getTransportTypeRef().getValue(), transportTypeByRef));
            }
        }
    }

    private static void translateRef(VersionOfObjectRefStructure ref, Map<String, org.rutebanken.tiamat.model.TransportType> transportTypeByRef) {
        org.rutebanken.tiamat.model.TransportType transportType = transportTypeByRef.get(ref.getRef());
        if (transportType == null) {
            return;
        }
        ref.setRef(transportType.getNetexId());
        if (isReferenceOnly(transportType)) {
            ref.setVersion(null);
            ref.setVersionRef("any");
        } else {
            ref.setVersion(String.valueOf(transportType.getVersion()));
        }
    }

    private Iterator<org.rutebanken.tiamat.model.Parking> getIteratorForParkingManualExport(Long exportJobId) {
        parkingRepository.initExportJobTable(exportJobId);
        int totalNbOfParkings = stopPlaceRepository.countStopsInExport(exportJobId);
        logger.info("Total nb of parkings to export:" + totalNbOfParkings);


        boolean isDataToExport = true;
        int totalparkingProcessed = 0;

        List<org.rutebanken.tiamat.model.Parking> completeParkingList = new ArrayList<>();

        while (isDataToExport) {

            Set<Long> batchIdsToExport = stopPlaceRepository.getNextBatchToProcess(exportJobId);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more parkings to export");
                isDataToExport = false;
            } else {
                List<org.rutebanken.tiamat.model.Parking> initializedParkings = parkingRepository.getParkingsInitializedForExport(batchIdsToExport);
                completeParkingList.addAll(initializedParkings);
                stopPlaceRepository.deleteProcessedIds(exportJobId, batchIdsToExport);
                totalparkingProcessed = totalparkingProcessed + batchIdsToExport.size();
                logger.info("total parking processed:" + totalparkingProcessed);
            }
        }

        return completeParkingList.iterator();
    }

    private Iterator<org.rutebanken.tiamat.model.PointOfInterest> getIteratorForPointOfInterestManualExport(Long exportJobId) {
        pointOfInterestRepository.initExportJobTable(exportJobId);
        int totalNbOfPointOfInterests = pointOfInterestRepository.countPOIInExport(exportJobId);
        logger.info("Total nb of point of interest to export:" + totalNbOfPointOfInterests);

        boolean isDataToExport = true;
        int totalPointOfInterestProcessed = 0;

        List<org.rutebanken.tiamat.model.PointOfInterest> completeList = new ArrayList<>();

        while (isDataToExport) {
            Set<Long> batchIdsToExport = pointOfInterestRepository.getNextBatchToProcess(exportJobId);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more point of interests to export");
                isDataToExport = false;
            } else {
                List<org.rutebanken.tiamat.model.PointOfInterest> initialized = pointOfInterestRepository.getPOIInitializedForExport(batchIdsToExport);
                completeList.addAll(initialized);
                pointOfInterestRepository.deleteProcessedIds(exportJobId, batchIdsToExport);
                totalPointOfInterestProcessed = totalPointOfInterestProcessed + batchIdsToExport.size();
                logger.info("total point of interests processed:" + totalPointOfInterestProcessed);
            }
        }

        return completeList.iterator();
    }

    private void preparePointsOfInterest(SiteFrame netexSiteFrame, List<PointOfInterest> initializedPoi) {
        Long poiCount = pointOfInterestRepository.countResult();
        if (poiCount > 0) {
            logger.info("POI count is {}, will create poi in publication delivery", poiCount);
            PointsOfInterestInFrame_RelStructure pointsOfInterestInFrame_relStructure = new PointsOfInterestInFrame_RelStructure();

            // Vérification d'identifiants dupliqués
            Set<String> seenIds = new HashSet<>();
            initializedPoi.removeIf(poi -> !seenIds.add(poi.getId()));

            setField(PointsOfInterestInFrame_RelStructure.class, "pointOfInterest", pointsOfInterestInFrame_relStructure, initializedPoi);
            netexSiteFrame.setPointsOfInterest(pointsOfInterestInFrame_relStructure);
        } else {
            logger.info("No poi to export");
        }
    }

    private void preparePointsOfInterestClassification(SiteFrame netexSiteFrame, List<PointOfInterestClassification> netexClassification) {
        Long poiClassificationCount = pointOfInterestClassificationRepository.countResult();
        if (poiClassificationCount > 0) {
            logger.info("POI count is {}, will create poi classifications in publication delivery", poiClassificationCount);

            Site_VersionFrameStructure.PointOfInterestClassifications pointOfInterestClassificationsInFrame_relStructure = new Site_VersionFrameStructure.PointOfInterestClassifications();

            // Vérification d'identifiants dupliqués
            Set<String> seenIds = new HashSet<>();
            netexClassification.removeIf(poiClass -> !seenIds.add(poiClass.getId()));

            setField(PointOfInterestClassificationsInFrame_RelStructure.class, "pointOfInterestClassification", pointOfInterestClassificationsInFrame_relStructure, netexClassification);
            netexSiteFrame.setPointOfInterestClassifications(pointOfInterestClassificationsInFrame_relStructure);
        } else {
            logger.info("No poi classifications to export");
        }
    }

    private void preparePointsOfInterestClassificationHierarchies(SiteFrame netexSiteFrame, List<org.rutebanken.tiamat.model.PointOfInterestClassification> pointOfInterestClassificationList) {
        org.rutebanken.netex.model.PointOfInterestClassificationHierarchyMembers_RelStructure pointOfInterestClassificationHierarchyMembers_relStructure = new org.rutebanken.netex.model.PointOfInterestClassificationHierarchyMembers_RelStructure();

        pointOfInterestClassificationList.forEach(pointOfInterestClassification -> {
            if (pointOfInterestClassification.getParent() != null && pointOfInterestClassification.getParent().getNetexId() != null) {
                org.rutebanken.netex.model.PointOfInterestClassificationHierarchyMemberStructure pointOfInterestClassificationHierarchyMemberStructure = new org.rutebanken.netex.model.PointOfInterestClassificationHierarchyMemberStructure();
                org.rutebanken.netex.model.PointOfInterestClassificationRefStructure parentClassificationRef = new org.rutebanken.netex.model.PointOfInterestClassificationRefStructure();
                parentClassificationRef.setVersion("any");
                parentClassificationRef.setRef(pointOfInterestClassification.getParent().getNetexId());

                org.rutebanken.netex.model.PointOfInterestClassificationRefStructure pointOfInterestClassificationRef = new org.rutebanken.netex.model.PointOfInterestClassificationRefStructure();
                pointOfInterestClassificationRef.setVersion("any");
                pointOfInterestClassificationRef.setRef(pointOfInterestClassification.getNetexId());

                pointOfInterestClassificationHierarchyMemberStructure.setParentClassificationRef(parentClassificationRef);
                pointOfInterestClassificationHierarchyMemberStructure.setPointOfInterestClassificationRef(pointOfInterestClassificationRef);
                pointOfInterestClassificationHierarchyMembers_relStructure.getClassificationHierarchyMember().add(pointOfInterestClassificationHierarchyMemberStructure);
            }
        });

        if (pointOfInterestClassificationHierarchyMembers_relStructure.getClassificationHierarchyMember().size() > 0) {
            org.rutebanken.netex.model.PointOfInterestClassificationHierarchiesInFrame_RelStructure pointOfInterestClassificationHierarchiesInFrame_RelStructure = new org.rutebanken.netex.model.PointOfInterestClassificationHierarchiesInFrame_RelStructure();

            org.rutebanken.netex.model.PointOfInterestClassificationHierarchy pointOfInterestClassificationHierarchy = new org.rutebanken.netex.model.PointOfInterestClassificationHierarchy();
            MultilingualString name = new MultilingualString();
            name.setValue("Main Hierarchy");
            pointOfInterestClassificationHierarchy.setName(name);
            pointOfInterestClassificationHierarchy.setVersion("any");
            pointOfInterestClassificationHierarchy.setId("1");

            pointOfInterestClassificationHierarchy.setMembers(pointOfInterestClassificationHierarchyMembers_relStructure);
            pointOfInterestClassificationHierarchiesInFrame_RelStructure.withPointOfInterestClassificationHierarchy(pointOfInterestClassificationHierarchy);
            netexSiteFrame.setPointOfInterestClassificationHierarchies(pointOfInterestClassificationHierarchiesInFrame_RelStructure);
        } else {
            logger.info("No poi classification hierarchies to export");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void launchBatchExport(Set<Long> stopPlacePrimaryIds, AtomicInteger mappedStopPlaceCount, List<JAXBElement<? extends EntityStructure>> listMembers, boolean shouldRecoverParents, boolean exportGeneratedMissingQuayser, Boolean exportExternalIds) {
        logger.info("There are stop places to export");

        List<org.rutebanken.tiamat.model.StopPlace> recoveredStopPlaces = stopPlaceRepository.getStopPlaceInitializedForExport(stopPlacePrimaryIds);

        recoveredStopPlaces.forEach(this::addAdditionalInfo);
        logger.info("Feed of addAdditionalInfo completed");

        NetexMappingIterator<org.rutebanken.tiamat.model.StopPlace, StopPlace> netexMappingIterator;

        if (shouldRecoverParents) {
            // Use Listening iterator to collect stop place IDs.
            ParentStopFetchingIterator parentStopFetchingIterator = new ParentStopFetchingIterator(recoveredStopPlaces.iterator(), stopPlaceRepository);
            netexMappingIterator = new NetexMappingIterator<>(netexMapper, parentStopFetchingIterator, StopPlace.class, mappedStopPlaceCount);
        } else {
            logger.info("Not parent iterator");
            netexMappingIterator = new NetexMappingIterator<>(netexMapper, recoveredStopPlaces.iterator(), StopPlace.class, mappedStopPlaceCount);
        }

        List<StopPlace> netexStopPlaces = new ArrayList<>();
        netexMappingIterator.forEachRemaining(netexStopPlaces::add);
        logger.info("Feed of netexStopPlaces completed");

        netexStopPlaces.forEach(netexStopPlace -> {
            if (netexStopPlace.getQuays() != null && netexStopPlace.getQuays().getQuayRefOrQuay() != null) {

                Quays_RelStructure quays = netexStopPlace.getQuays();
                Quays_RelStructure quaysReference = netexObjectFactory.createQuays_RelStructure();

                quays.getQuayRefOrQuay().forEach(quay -> {
                    Quay netexQuay = (Quay) quay.getValue();

                    if (!exportExternalIds) {
                        KeyListStructure keyList = netexQuay.getKeyList();
                        if (keyList != null && keyList.getKeyValue() != null) {
                            keyList.getKeyValue().removeIf(kv -> EXTERNAL_REF.equals(kv.getKey()));
                        }
                    }

                    boolean isAutoGenerated = netexQuay.getKeyList().getKeyValue().stream()
                            .anyMatch(keyValue -> "automaticaly-created-missing-quay".equals(keyValue.getKey())
                                    && "true".equals(keyValue.getValue()));

                    if (exportGeneratedMissingQuayser || !isAutoGenerated) {
                        netexQuay.getKeyList().getKeyValue().removeIf(
                                keyValue -> "automaticaly-created-missing-quay".equals(keyValue.getKey())
                                        && "false".equals(keyValue.getValue())
                        );

                        listMembers.add(netexObjectFactory.createQuay(netexQuay));

                        QuayRefStructure quayRefStructure = new QuayRefStructure();
                        quayRefStructure.setRef(String.valueOf(netexQuay.getId()));
                        quayRefStructure.setVersion(netexQuay.getVersion());

                        quaysReference.getQuayRefOrQuay().add(netexObjectFactory.createQuayRef(quayRefStructure));
                    }
                });

                if (!quaysReference.getQuayRefOrQuay().isEmpty()) {
                    netexStopPlace.setQuays(quaysReference);
                } else {
                    netexStopPlace.getQuays().getQuayRefOrQuay().clear();
                    netexStopPlace.setQuays(null);
                }
            }

            if (!exportExternalIds) {
                KeyListStructure keyList = netexStopPlace.getKeyList();
                if (keyList != null && keyList.getKeyValue() != null) {
                    keyList.getKeyValue().removeIf(kv -> EXTERNAL_REF.equals(kv.getKey()));
                }
            }

            listMembers.add(netexObjectFactory.createStopPlace(netexStopPlace));
        });

        logger.info("Feed of listmembers completed.");
    }

    private void addAdditionalInfo(org.rutebanken.tiamat.model.StopPlace stopPlace) {
        if (stopPlace.getTransportMode() == null) {
            VehicleModeEnumeration transportMode = TiamatVehicleModeStopPlacetypeMapping.getVehicleModeEnumeration(stopPlace.getStopPlaceType());
            stopPlace.setTransportMode(transportMode);
        }

        for (org.rutebanken.tiamat.model.Quay quay : stopPlace.getQuays()) {
            if (quay.getSiteRef() == null) {
                org.rutebanken.tiamat.model.SiteRefStructure siteRef = new org.rutebanken.tiamat.model.SiteRefStructure();
                siteRef.setRef(stopPlace.getNetexId());
                quay.setSiteRef(siteRef);
            }

            if (quay.getTransportMode() == null) {
                quay.setTransportMode(stopPlace.getTransportMode());
            }
        }
    }

    private void prepareTopographicPlaces(AtomicInteger mappedTopographicPlacesCount, List<JAXBElement<? extends EntityStructure>> listMembers, Long jobid) {
        Iterator<TopographicPlace> relevantTopographicPlacesIterator;

        relevantTopographicPlacesIterator = prepareTopographicPlacesIteratorForExportJob(jobid);

        if (relevantTopographicPlacesIterator.hasNext()) {
            NetexMappingIterator<TopographicPlace, org.rutebanken.netex.model.TopographicPlace> topographicPlaceNetexMappingIterator = new NetexMappingIterator<>(
                    netexMapper, relevantTopographicPlacesIterator, org.rutebanken.netex.model.TopographicPlace.class, mappedTopographicPlacesCount);

            List<org.rutebanken.netex.model.TopographicPlace> netexTopographicPlaces = new ArrayList<>();
            topographicPlaceNetexMappingIterator.forEachRemaining(netexTopographicPlaces::add);

            netexTopographicPlaces.forEach(topographicPlace -> {
                JAXBElement<org.rutebanken.netex.model.TopographicPlace> jaxbElementTopographicPlace = netexObjectFactory.createTopographicPlace(topographicPlace);
                listMembers.add(jaxbElementTopographicPlace);
            });
        }
    }

    private Iterator<TopographicPlace> prepareTopographicPlacesIteratorForExportJob(Long jobid) {

        topographicPlaceRepository.initExportJobTable(jobid);
        topographicPlaceRepository.addParentTopographicPlacesToExportJobTable(jobid);

        int totalNbOfTopographicPlaces = stopPlaceRepository.countStopsInExport(jobid);
        logger.info("Total nb of topographicPlaces to export:" + totalNbOfTopographicPlaces);


        boolean isDataToExport = true;
        int totalTopographicPlacesProcessed = 0;

        List<org.rutebanken.tiamat.model.TopographicPlace> completeTopographicPlacesList = new ArrayList<>();

        while (isDataToExport) {
            Set<Long> batchIdsToExport = stopPlaceRepository.getNextBatchToProcess(jobid);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more topographic places to export");
                isDataToExport = false;
            } else {
                List<org.rutebanken.tiamat.model.TopographicPlace> initializedTopos = topographicPlaceRepository.getTopoPlacesInitializedForExport(batchIdsToExport);
                completeTopographicPlacesList.addAll(initializedTopos);
                stopPlaceRepository.deleteProcessedIds(jobid, batchIdsToExport);
                totalTopographicPlacesProcessed = totalTopographicPlacesProcessed + batchIdsToExport.size();
                logger.info("total topographic places processed:" + totalTopographicPlacesProcessed);
            }
        }

        return completeTopographicPlacesList.iterator();

    }

    private void prepareTariffZones(AtomicInteger mappedTariffZonesCount, List<JAXBElement<? extends EntityStructure>> listMembers, Long jobid, Set<Long> listStopPlaces, String prefix) {
        Iterator<org.rutebanken.tiamat.model.TariffZone> tariffZoneIterator;

        tariffZoneIterator = prepareTariffZonesIteratorForExportJob(jobid, listStopPlaces);

        if (tariffZoneIterator.hasNext()) {
            NetexMappingIterator<org.rutebanken.tiamat.model.TariffZone, org.rutebanken.netex.model.TariffZone> tariffZoneMappingIterator =
                    new NetexMappingIterator<>(netexMapper, tariffZoneIterator, org.rutebanken.netex.model.TariffZone.class, mappedTariffZonesCount);

            List<org.rutebanken.netex.model.TariffZone> tariffZones = new ArrayList<>();
            tariffZoneMappingIterator.forEachRemaining(tariffZones::add);
            List<JAXBElement<? extends EntityStructure>> jaxbElementList = new ArrayList<>();
            tariffZones.forEach(tariffZone -> {
                JAXBElement<org.rutebanken.netex.model.TariffZone> jaxbElementTariffZone = netexObjectFactory.createTariffZone(tariffZone);
                jaxbElementList.add(jaxbElementTariffZone);
            });
            desanitizeKeyValues(jaxbElementList, prefix);
            listMembers.addAll(jaxbElementList);
        } else {
            logger.info("No tariff zones to export");
        }
    }

    private Iterator<TariffZone> prepareTariffZonesIteratorForExportJob(Long jobid, Set<Long> listStopPlaces) {

        tariffZoneRepository.initExportJobTable(jobid, listStopPlaces);

        int totalNbOfTariffZones = stopPlaceRepository.countStopsInExport(jobid);
        logger.info("Total nb of tariff zones to export:" + totalNbOfTariffZones);


        boolean isDataToExport = true;
        int totalTariffZonesProcessed = 0;

        List<org.rutebanken.tiamat.model.TariffZone> completeTariffZonesList = new ArrayList<>();

        while (isDataToExport) {
            Set<Long> batchIdsToExport = stopPlaceRepository.getNextBatchToProcess(jobid);
            if (batchIdsToExport == null || batchIdsToExport.size() == 0) {
                logger.info("no more tariff zones to export");
                isDataToExport = false;
            } else {
                List<org.rutebanken.tiamat.model.TariffZone> initializedTariffZones = tariffZoneRepository.getTariffZonesInitializedForExport(batchIdsToExport);
                completeTariffZonesList.addAll(initializedTariffZones);
                stopPlaceRepository.deleteProcessedIds(jobid, batchIdsToExport);
                totalTariffZonesProcessed = totalTariffZonesProcessed + batchIdsToExport.size();
                logger.info("total tariff zones processed:" + totalTariffZonesProcessed);
            }
        }

        return completeTariffZonesList.iterator();

    }


    /*
     * SI possible tout ça à mettre en amont de la génération du xml
     * NB : la suppression de standalone ok en amont
     */

    /**
     * Set field value with reflection.
     * Used for setting list values in netex model.
     */
    private void setField(Class clazz, String fieldName, Object instance, Object fieldValue) {
        try {
            Field field = clazz.getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(instance, fieldValue);
        } catch (IllegalAccessException | NoSuchFieldException e) {
            throw new RuntimeException("Cannot set field " + fieldName + " of " + instance, e);
        }
    }

    private Marshaller createMarshaller() throws JAXBException, IOException, SAXException {
        Marshaller marshaller = publicationDeliveryContext.createMarshaller();
        marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
        marshaller.setProperty(Marshaller.JAXB_SCHEMA_LOCATION, "");
        marshaller.setProperty(Marshaller.JAXB_ENCODING, "UTF-8");
        marshaller.setProperty(Marshaller.JAXB_FRAGMENT, Boolean.TRUE);
        marshaller.setProperty("org.glassfish.jaxb.xmlHeaders", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>");

        if (validateAgainstSchema) {
            marshaller.setSchema(neTExValidator.getSchema());
        }

        return marshaller;
    }
}
