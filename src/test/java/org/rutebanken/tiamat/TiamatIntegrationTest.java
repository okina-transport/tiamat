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

package org.rutebanken.tiamat;

import org.rutebanken.tiamat.service.parking.ParkingInseeCodeResolver;
import com.hazelcast.core.HazelcastInstance;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.entur.gbfs.http.GBFSHttpClient;
import org.entur.gbfs.mapper.GBFSMapper;
import org.entur.gbfs.validation.GbfsValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.locationtech.jts.geom.GeometryFactory;
import org.rutebanken.helper.organisation.ReflectionAuthorizationService;
import org.rutebanken.helper.organisation.RoleAssignmentExtractor;
import org.rutebanken.tiamat.domain.ChouetteInfo;
import org.rutebanken.tiamat.domain.Provider;
import org.rutebanken.tiamat.model.StopPlace;
import org.rutebanken.tiamat.netex.id.GeneratedIdState;
import org.rutebanken.tiamat.repository.AccessibilityAssessmentRepository;
import org.rutebanken.tiamat.repository.CacheProviderRepository;
import org.rutebanken.tiamat.repository.GroupOfStopPlacesRepository;
import org.rutebanken.tiamat.repository.ParkingAreasRepository;
import org.rutebanken.tiamat.repository.ParkingRepository;
import org.rutebanken.tiamat.repository.PathJunctionRepository;
import org.rutebanken.tiamat.repository.PathLinkRepository;
import org.rutebanken.tiamat.repository.PointOfInterestRepository;
import org.rutebanken.tiamat.repository.QuayRepository;
import org.rutebanken.tiamat.repository.StopPlaceRepository;
import org.rutebanken.tiamat.repository.TagRepository;
import org.rutebanken.tiamat.repository.TariffZoneRepository;
import org.rutebanken.tiamat.repository.TopographicPlaceRepository;
import org.rutebanken.tiamat.service.BlobStoreService;
import org.rutebanken.tiamat.service.TariffZonesLookupService;
import org.rutebanken.tiamat.service.TopographicPlaceLookupService;
import org.rutebanken.tiamat.service.stopplace.StopPlaceQuayDeleterToChouette;
import org.rutebanken.tiamat.versioning.VersionCreator;
import org.rutebanken.tiamat.versioning.save.GroupOfStopPlacesSaverService;
import org.rutebanken.tiamat.versioning.save.ParkingVersionedSaverService;
import org.rutebanken.tiamat.versioning.save.StopPlaceVersionedSaverService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.rutebanken.tiamat.netex.id.GaplessIdGeneratorService.INITIAL_LAST_ID;


@SpringBootTest(webEnvironment= SpringBootTest.WebEnvironment.RANDOM_PORT, classes = TiamatTestApplication.class)
@ActiveProfiles("test")
@EnableAspectJAutoProxy(proxyTargetClass = true)
public abstract class TiamatIntegrationTest {

    private static final Logger logger = LoggerFactory.getLogger(TiamatIntegrationTest.class);

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PostgresTestContainer::getJdbcUrl);
        registry.add("spring.datasource.username", PostgresTestContainer.INSTANCE::getUsername);
        registry.add("spring.datasource.password", PostgresTestContainer.INSTANCE::getPassword);
    }

    @Autowired
    protected GroupOfStopPlacesRepository groupOfStopPlacesRepository;


    @Autowired
    protected GroupOfStopPlacesSaverService groupOfStopPlacesSaverService;

    @Autowired
    protected StopPlaceRepository stopPlaceRepository;

    @Autowired
    protected PointOfInterestRepository poiRepository;

    @Autowired
    protected StopPlaceVersionedSaverService stopPlaceVersionedSaverService;

    @Autowired
    protected ParkingRepository parkingRepository;

    @Autowired
    protected ParkingVersionedSaverService parkingVersionedSaverService;

    @Autowired
    protected ParkingAreasRepository parkingAreasRepository;

    @Autowired
    protected AccessibilityAssessmentRepository accessibilityAssessmentRepository;

    @Autowired
    protected TopographicPlaceRepository topographicPlaceRepository;

    @Autowired
    protected PathLinkRepository pathLinkRepository;

    @Autowired
    protected PathJunctionRepository pathJunctionRepository;

    @Autowired
    protected QuayRepository quayRepository;

    @Autowired
    protected GeometryFactory geometryFactory;

    @Autowired
    protected TariffZoneRepository tariffZoneRepository;

    @Autowired
    protected HazelcastInstance hazelcastInstance;

    @Autowired
    protected GeneratedIdState generatedIdState;

    @Autowired
    protected EntityManagerFactory entityManagerFactory;

    @Autowired
    private TopographicPlaceLookupService topographicPlaceLookupService;

    @Autowired
    private TariffZonesLookupService tariffZonesLookupService;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    protected VersionCreator versionCreator;

    @Autowired
    protected RoleAssignmentExtractor roleAssignmentExtractor;

    @MockitoBean
    protected CacheProviderRepository providerRepository ;

    @MockitoBean
    protected BlobStoreService blobStoreService ;

    @MockitoBean
    protected StopPlaceQuayDeleterToChouette stopPlaceQuayDeleterToChouette;

    @Autowired
    protected ReflectionAuthorizationService reflectionAuthorizationService;

    @MockitoBean
    public GBFSMapper gbfsMapper;

    @MockitoBean
    public GbfsValidator gbfsValidator;

    @MockitoBean
    public GBFSHttpClient gbfsHttpClient;

    @MockitoBean
    protected ParkingInseeCodeResolver parkingInseeCodeResolver;

    @Value("${local.server.port}")
    protected int port;

    @BeforeEach
    public void initProviderRepository() {

        Provider prov1 = createProvider("PROV1", 2L);

        List<Provider> providers = new ArrayList<>();
        providers.add(createProvider("test",1L));
        providers.add(prov1);
        providers.add(createProvider("PROV2",3L));

        when(providerRepository.getProviders()).thenReturn(providers);
        when(providerRepository.getProvider(anyLong())).thenReturn(providers.get(0));
        when(providerRepository.getByReferential("PROV1")).thenReturn(Optional.of(prov1));
        when(stopPlaceQuayDeleterToChouette.delete(any())).thenReturn("");

      //  when(reflectionAuthorizationService.isAuthorized(eq(ROLE_EDIT_STOPS),any())).thenReturn(true);


        doNothing().when(blobStoreService).upload(isA(String.class), isA(File.class));


    }

    private Provider createProvider(String providerName, long id){
        ChouetteInfo chouetteInfo = new ChouetteInfo();
        chouetteInfo.codeIdfm = providerName;
        chouetteInfo.id = id;
        chouetteInfo.xmlns = "xmlns";
        chouetteInfo.xmlnsurl = "http://xmlns";
        chouetteInfo.referential = providerName;
        chouetteInfo.organisation = providerName;
        chouetteInfo.idfm = true;
        chouetteInfo.codeIdfm = providerName;

        Provider provider = new Provider();
        provider.id=id;
        provider.name = providerName;
        provider.chouetteInfo = chouetteInfo;
        return provider;
    }

    @BeforeEach
    @AfterEach
    public void clearRepositories() {

        groupOfStopPlacesRepository.flush();
        groupOfStopPlacesRepository.deleteAll();

        stopPlaceRepository.flush();

        pathLinkRepository.deleteAll();
        pathLinkRepository.flush();

        stopPlaceRepository.findAll().stream()
                .filter(StopPlace::isParentStopPlace)
                .forEach(sp -> {
                    stopPlaceRepository.delete(sp);
                });
        stopPlaceRepository.flush();
        stopPlaceRepository.deleteAll();

        stopPlaceRepository.flush();

        quayRepository.deleteAll();
        quayRepository.flush();

        topographicPlaceRepository.deleteAll();
        topographicPlaceRepository.flush();
        topographicPlaceLookupService.reset();

        parkingRepository.deleteAll();
        parkingRepository.flush();

        // Parking areas and accessibility assessments saved on their own (without a parent stop place or parking)
        // are not removed by the deletions above. They must be removed because the id generation is reset below:
        // otherwise, the next generated netex ids would collide with the ones still in database.
        parkingAreasRepository.deleteAll();
        parkingAreasRepository.flush();

        accessibilityAssessmentRepository.deleteAll();
        accessibilityAssessmentRepository.flush();

        tariffZoneRepository.deleteAll();
        tariffZoneRepository.flush();
        tariffZonesLookupService.reset();

        clearIdGeneration();

        tagRepository.deleteAll();
        tagRepository.flush();
    }

    /**
     * Clear id_generator table and reset available ID queues and last IDs for entities.
     */
    private void clearIdGeneration() {

        EntityManager entityManager = entityManagerFactory.createEntityManager();
        EntityTransaction transaction = entityManager.getTransaction();
        transaction.begin();

        generatedIdState.getRegisteredEntityNames().forEach(entityName -> {
            hazelcastInstance.getQueue(entityName).clear();
            generatedIdState.setLastIdForEntity(entityName, INITIAL_LAST_ID);
            generatedIdState.getClaimedIdListForEntity(entityName).clear();
        });

        int updated = entityManager.createNativeQuery("DELETE FROM id_generator").executeUpdate();
        logger.debug("Cleared id generator table. deleted: {}", updated);
        transaction.commit();
        entityManager.close();
    }
}
