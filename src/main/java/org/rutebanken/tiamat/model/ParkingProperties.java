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

package org.rutebanken.tiamat.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import javax.xml.datatype.Duration;
import java.util.ArrayList;
import java.util.List;


@Entity
public class ParkingProperties
        extends VersionedChildStructure {

    @Enumerated(EnumType.STRING)
    @ElementCollection(targetClass = ParkingUserEnumeration.class, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    // @Fetch(FetchMode.SUBSELECT) required otherwise hibernate fails at start with exception
    // org.hibernate.loader.MultipleBagFetchException: cannot simultaneously fetch multiple bags
    protected List<ParkingUserEnumeration> parkingUserTypes;

    @Enumerated(EnumType.STRING)
    @ElementCollection(targetClass = ParkingVehicleEnumeration.class, fetch = FetchType.EAGER)
    protected List<ParkingVehicleEnumeration> parkingVehicleTypes;

    @Enumerated(EnumType.STRING)
    @ElementCollection(targetClass = ParkingStayEnumeration.class, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    protected List<ParkingStayEnumeration> parkingStayList;

    @Convert(converter = XmlDurationAttributeConverter.class)
    protected Duration maximumStay;

    protected Boolean secureParking;

    @Enumerated(EnumType.STRING)
    protected BayGeometryEnumeration bayGeometry;

    @Enumerated(EnumType.STRING)
    protected ParkingVisibilityEnumeration parkingVisibility;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    protected List<String> transportTypeRefs = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    protected List<ParkingCapacity> spaces;

    @Transient
    protected ParkingTariffRefs_RelStructure charges;

    public List<ParkingUserEnumeration> getParkingUserTypes() {
        if (parkingUserTypes == null) {
            parkingUserTypes = new ArrayList<>();
        }
        return this.parkingUserTypes;
    }

    public List<ParkingVehicleEnumeration> getParkingVehicleTypes() {
        if (parkingVehicleTypes == null) {
            parkingVehicleTypes = new ArrayList<>();
        }
        return this.parkingVehicleTypes;
    }

    public List<ParkingStayEnumeration> getParkingStayList() {
        if (parkingStayList == null) {
            parkingStayList = new ArrayList<>();
        }
        return this.parkingStayList;
    }

    public Duration getMaximumStay() {
        return maximumStay;
    }

    public void setMaximumStay(Duration value) {
        this.maximumStay = value;
    }

    public List<ParkingCapacity> getSpaces() {
        return spaces;
    }

    public void setSpaces(List<ParkingCapacity> value) {
        this.spaces = value;
    }

    public ParkingTariffRefs_RelStructure getCharges() {
        return charges;
    }

    public void setCharges(ParkingTariffRefs_RelStructure value) {
        this.charges = value;
    }


    public Boolean getSecureParking() {
        return secureParking;
    }

    public void setSecureParking(Boolean secureParking) {
        this.secureParking = secureParking;
    }

    public BayGeometryEnumeration getBayGeometry() {
        return bayGeometry;
    }

    public void setBayGeometry(BayGeometryEnumeration bayGeometry) {
        this.bayGeometry = bayGeometry;
    }

    public ParkingVisibilityEnumeration getParkingVisibility() {
        return parkingVisibility;
    }

    public void setParkingVisibility(ParkingVisibilityEnumeration parkingVisibility) {
        this.parkingVisibility = parkingVisibility;
    }

    public List<String> getTransportTypeRefs() {
        if (transportTypeRefs == null) {
            transportTypeRefs = new ArrayList<>();
        }
        return transportTypeRefs;
    }

    public void setTransportTypeRefs(List<String> transportTypeRefs) {
        this.transportTypeRefs = transportTypeRefs;
    }
}
