package org.rutebanken.tiamat.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "parking_entrance")
public class ParkingEntrance extends ParkingEntranceForVehicles__VersionStructure {

    @Id
    @GeneratedValue(generator = "sequence_per_table_generator")
    @Schema(description = "Unique id for the entity")
    private Long id;

    private String netexId;

    private String version;

    private BigDecimal longitude;

    private BigDecimal latitude;

    @Column(name = "public_code")
    private String entrancePublicCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "entrance_type")
    private EntranceEnumeration entranceKind;

    @Column(name = "is_external")
    private Boolean external;

    @Column(name = "is_entry")
    private Boolean entry;

    @Column(name = "is_exit")
    private Boolean exit;

    @Column(name = "width")
    private BigDecimal entranceWidth;

    @Column(name = "height")
    private BigDecimal entranceHeight;

    private String areaRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "gated")
    private GatedEnumeration gated;

    @Enumerated(EnumType.STRING)
    @Column(name = "lighting")
    private LightingEnumeration lighting;

    public String getNetexId() {
        return netexId;
    }

    public void setNetexId(String netexId) {
        this.netexId = netexId;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public String getEntrancePublicCode() {
        return entrancePublicCode;
    }

    public void setEntrancePublicCode(String entrancePublicCode) {
        this.entrancePublicCode = entrancePublicCode;
    }

    public EntranceEnumeration getEntranceKind() {
        return entranceKind;
    }

    public void setEntranceKind(EntranceEnumeration entranceKind) {
        this.entranceKind = entranceKind;
    }

    public Boolean getExternal() {
        return external;
    }

    public void setExternal(Boolean external) {
        this.external = external;
    }

    public Boolean getEntry() {
        return entry;
    }

    public void setEntry(Boolean entry) {
        this.entry = entry;
    }

    public Boolean getExit() {
        return exit;
    }

    public void setExit(Boolean exit) {
        this.exit = exit;
    }

    public BigDecimal getEntranceWidth() {
        return entranceWidth;
    }

    public void setEntranceWidth(BigDecimal entranceWidth) {
        this.entranceWidth = entranceWidth;
    }

    public BigDecimal getEntranceHeight() {
        return entranceHeight;
    }

    public void setEntranceHeight(BigDecimal entranceHeight) {
        this.entranceHeight = entranceHeight;
    }

    public String getAreaRef() {
        return areaRef;
    }

    public void setAreaRef(String areaRef) {
        this.areaRef = areaRef;
    }

    @Override
    public GatedEnumeration getGated() {
        return gated;
    }

    @Override
    public void setGated(GatedEnumeration value) {
        this.gated = value;
    }

    @Override
    public LightingEnumeration getLighting() {
        return lighting;
    }

    @Override
    public void setLighting(LightingEnumeration value) {
        this.lighting = value;
    }
}
