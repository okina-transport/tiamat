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

package org.rutebanken.tiamat.netex.mapping.converter;

import ma.glasnost.orika.MapperFacade;
import ma.glasnost.orika.MappingContext;
import ma.glasnost.orika.converter.BidirectionalConverter;
import ma.glasnost.orika.metadata.Type;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.rutebanken.netex.model.*;
import org.rutebanken.tiamat.model.ParkingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ParkingPropertiesListConverter extends BidirectionalConverter<List<ParkingProperties>, ParkingProperties_RelStructure> {

    private static final ObjectFactory netexObjectFactory = new ObjectFactory();

    private static final Logger logger = LoggerFactory.getLogger(ParkingPropertiesListConverter.class);

    @Override
    public ParkingProperties_RelStructure convertTo(List<ParkingProperties> parkingPropertiesList, Type<ParkingProperties_RelStructure> destinationType, MappingContext mappingContext) {
        if(parkingPropertiesList == null || parkingPropertiesList.isEmpty()) {
            return null;
        }
        ParkingProperties_RelStructure parkingProperties_relStructure = new ParkingProperties_RelStructure();

        logger.debug("Mapping {} parkingPropertiesList to netex", parkingPropertiesList.size());

        parkingPropertiesList.forEach(parkingProperties ->
                parkingProperties_relStructure.getParkingProperties().add(toNetexParkingProperties(parkingProperties, mapperFacade)));
        return parkingProperties_relStructure;
    }

    public static org.rutebanken.netex.model.ParkingProperties toNetexParkingProperties(ParkingProperties parkingProperties, MapperFacade mapperFacade) {
        ParkingCapacities_RelStructure parkingCapacities_relStructure = new ParkingCapacities_RelStructure();
        for (org.rutebanken.tiamat.model.ParkingCapacity space : CollectionUtils.emptyIfNull(parkingProperties.getSpaces())) {
            ParkingCapacity parkingCapacity = new ParkingCapacity();
            parkingCapacity.setId(space.getNetexId());
            parkingCapacity.setVersion(String.valueOf(space.getVersion()));
            parkingCapacity.withParkingUserType(mapperFacade.map(space.getParkingUserType(), ParkingUserEnumeration.class));
            parkingCapacity.withParkingVehicleType(mapperFacade.map(space.getParkingVehicleType(), ParkingVehicleEnumeration.class));
            if (StringUtils.isNotBlank(space.getTransportTypeRef())) {
                parkingCapacity.withTransportTypeRef(netexObjectFactory.createTransportTypeRef(
                        new TransportTypeRefStructure().withRef(space.getTransportTypeRef()).withVersion("any")));
            }
            parkingCapacity.withParkingStayType(mapperFacade.map(space.getParkingStayType(), ParkingStayEnumeration.class));
            parkingCapacity.withNumberOfSpaces(space.getNumberOfSpaces());
            parkingCapacity.withNumberOfSpacesWithRechargePoint(space.getNumberOfSpacesWithRechargePoint());
            parkingCapacities_relStructure.getParkingCapacityRefOrParkingCapacity().add(parkingCapacity);
        }

        final org.rutebanken.netex.model.ParkingProperties netexParkingProperties = new org.rutebanken.netex.model.ParkingProperties();
        netexParkingProperties.setId(parkingProperties.getNetexId());
        netexParkingProperties.setVersion(String.valueOf(parkingProperties.getVersion()));
        netexParkingProperties.getParkingUserTypes().addAll(mapperFacade.mapAsList(parkingProperties.getParkingUserTypes(), ParkingUserEnumeration.class));
        netexParkingProperties.getParkingVehicleTypes().addAll(mapperFacade.mapAsList(parkingProperties.getParkingVehicleTypes(), ParkingVehicleEnumeration.class));
        if (CollectionUtils.isNotEmpty(parkingProperties.getTransportTypeRefs())) {
            TransportTypeRefs_RelStructure vehicleTypes = new TransportTypeRefs_RelStructure();
            parkingProperties.getTransportTypeRefs().forEach(ref -> vehicleTypes.getTransportTypeRef().add(
                    netexObjectFactory.createTransportTypeRef(new TransportTypeRefStructure().withRef(ref).withVersion("any"))));
            netexParkingProperties.setVehicleTypes(vehicleTypes);
        }
        netexParkingProperties.getParkingStayList().addAll(mapperFacade.mapAsList(parkingProperties.getParkingStayList(), ParkingStayEnumeration.class));
        netexParkingProperties.setMaximumStay(parkingProperties.getMaximumStay());
        netexParkingProperties.setSecureParking(parkingProperties.getSecureParking());
        netexParkingProperties.setBayGeometry(mapperFacade.map(parkingProperties.getBayGeometry(), BayGeometryEnumeration.class));
        netexParkingProperties.setParkingVisibility(mapperFacade.map(parkingProperties.getParkingVisibility(), ParkingVisibilityEnumeration.class));
        if (!parkingCapacities_relStructure.getParkingCapacityRefOrParkingCapacity().isEmpty()) {
            parkingCapacities_relStructure.setModificationSet(ModificationSetEnumeration.ALL);
            netexParkingProperties.withSpaces(parkingCapacities_relStructure);
        }
        return netexParkingProperties;
    }

    @Override
    public List<ParkingProperties> convertFrom(ParkingProperties_RelStructure parkingProperties_relStructure, Type<List<ParkingProperties>> destinationType, MappingContext mappingContext) {
        logger.debug("Mapping {} quays to internal model", parkingProperties_relStructure != null ? parkingProperties_relStructure.getParkingProperties().size() : 0);
        List<ParkingProperties> parkingPropertiesList = new ArrayList<>();
        if (parkingProperties_relStructure != null && parkingProperties_relStructure.getParkingProperties() != null) {
            parkingProperties_relStructure.getParkingProperties().stream()
                    .map(netexParkingProperty -> {
                        if (!StringUtils.isNumeric(netexParkingProperty.getVersion())){
                            netexParkingProperty.setVersion("1");
                        }

                        return mapperFacade.map(netexParkingProperty, ParkingProperties.class);
                    })
                    .forEach(parkingPropertiesList::add);
        }

        return parkingPropertiesList;
    }
}
