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

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import java.math.BigDecimal;

@MappedSuperclass
public class VehicleChargingEquipment_VersionStructure
        extends PlaceEquipment_VersionStructure {

    protected Boolean freeRecharging;
    protected Boolean reservationRequired;
    @Column(length = 1000)
    protected String reservationUrl;
    protected BigDecimal maximumPower;
    protected BigDecimal gridVoltage;

    public Boolean isFreeRecharging() {
        return freeRecharging;
    }

    public void setFreeRecharging(Boolean value) {
        this.freeRecharging = value;
    }

    public Boolean isReservationRequired() {
        return reservationRequired;
    }

    public void setReservationRequired(Boolean value) {
        this.reservationRequired = value;
    }

    public String getReservationUrl() {
        return reservationUrl;
    }

    public void setReservationUrl(String value) {
        this.reservationUrl = value;
    }

    public BigDecimal getMaximumPower() {
        return maximumPower;
    }

    public void setMaximumPower(BigDecimal value) {
        this.maximumPower = value;
    }

    public BigDecimal getGridVoltage() {
        return gridVoltage;
    }

    public void setGridVoltage(BigDecimal value) {
        this.gridVoltage = value;
    }
}
