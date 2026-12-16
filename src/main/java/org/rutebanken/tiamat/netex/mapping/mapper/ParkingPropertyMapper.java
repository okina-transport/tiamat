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

package org.rutebanken.tiamat.netex.mapping.mapper;

import jakarta.xml.bind.JAXBElement;
import ma.glasnost.orika.CustomMapper;
import ma.glasnost.orika.MappingContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.rutebanken.netex.model.TransportTypeRefStructure;
import org.rutebanken.tiamat.model.ParkingCapacity;
import org.rutebanken.tiamat.model.ParkingProperties;
import org.rutebanken.tiamat.model.ParkingVehicleEnumeration;

import java.util.ArrayList;
import java.util.List;


public class ParkingPropertyMapper extends CustomMapper<org.rutebanken.netex.model.ParkingProperties, ParkingProperties> {

    @Override
    public void mapAtoB(org.rutebanken.netex.model.ParkingProperties netexParkingProperties, ParkingProperties tiamatParkingProperties, MappingContext context) {
        super.mapAtoB(netexParkingProperties, tiamatParkingProperties, context);
        tiamatParkingProperties.getParkingVehicleTypes().clear();
        tiamatParkingProperties.getParkingVehicleTypes().addAll(CollectionUtils.emptyIfNull(netexParkingProperties.getParkingVehicleTypes()).stream()
                .map(ppt -> ParkingVehicleEnumeration.fromValue(ppt.value()))
                .distinct()
                .toList());

        tiamatParkingProperties.getTransportTypeRefs().clear();
        if (netexParkingProperties.getVehicleTypes() != null) {
            netexParkingProperties.getVehicleTypes().getTransportTypeRef().stream()
                    .map(JAXBElement::getValue)
                    .map(TransportTypeRefStructure::getRef)
                    .filter(StringUtils::isNotBlank)
                    .forEach(tiamatParkingProperties.getTransportTypeRefs()::add);
        }

        List<ParkingCapacity> spaces = new ArrayList<>();
        if (netexParkingProperties.getSpaces() != null) {
            netexParkingProperties.getSpaces().getParkingCapacityRefOrParkingCapacity().stream()
                    .filter(org.rutebanken.netex.model.ParkingCapacity.class::isInstance)
                    .map(org.rutebanken.netex.model.ParkingCapacity.class::cast)
                    .map(capacity -> mapperFacade.map(capacity, ParkingCapacity.class, context))
                    .forEach(spaces::add);
        }
        tiamatParkingProperties.setSpaces(spaces);
    }

    @Override
    public void mapBtoA(ParkingProperties tiamatParkingProperties, org.rutebanken.netex.model.ParkingProperties netexParkingProperties, MappingContext context) {
        super.mapBtoA(tiamatParkingProperties, netexParkingProperties, context);
        netexParkingProperties.getParkingVehicleTypes().clear();
        netexParkingProperties.getParkingVehicleTypes().addAll(CollectionUtils.emptyIfNull(tiamatParkingProperties.getParkingVehicleTypes()).stream()
                .map(ppt -> org.rutebanken.netex.model.ParkingVehicleEnumeration.fromValue(ppt.value()))
                .distinct()
                .toList());
    }
}
