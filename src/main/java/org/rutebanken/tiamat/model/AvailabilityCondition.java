package org.rutebanken.tiamat.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
public class AvailabilityCondition extends EntityInVersionStructure {

    @OneToMany(cascade = CascadeType.ALL)
    Set<DayType> dayTypes = new HashSet<>();

    @OneToMany(cascade = CascadeType.ALL)
    @JoinTable(name = "availability_condition_time_bands",
            joinColumns = @JoinColumn(name = "availability_condition_id"),
            inverseJoinColumns = @JoinColumn(name = "time_bands_id"))
    Set<TimeBand> timeBands = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "availability_condition_operating_days", joinColumns = @JoinColumn(name = "availability_condition_id"))
    @OrderColumn(name = "day_order")
    List<OperatingDayValue> operatingDays = new ArrayList<>();

    boolean isAvailable;

    @Column(name = "imported_id")
    String importedId;

    @Column(name = "with_condition_ref")
    String withConditionRef;

    @Column(name = "with_condition_ref_external")
    Boolean withConditionRefExternal;

    public Set<DayType> getDayTypes() {
        return dayTypes;
    }

    public void setDayTypes(Set<DayType> dayTypes) {
        this.dayTypes = dayTypes;
    }

    public boolean isAvailable() {
        return isAvailable;
    }

    public void setAvailable(boolean available) {
        isAvailable = available;
    }

    public Set<TimeBand> getTimeBands() {
        return timeBands;
    }

    public void setTimeBands(Set<TimeBand> timeBands) {
        this.timeBands = timeBands;
    }

    public List<OperatingDayValue> getOperatingDays() {
        if (operatingDays == null) {
            operatingDays = new ArrayList<>();
        }
        return operatingDays;
    }

    public void setOperatingDays(List<OperatingDayValue> operatingDays) {
        this.operatingDays = operatingDays;
    }

    public String getImportedId() {
        return importedId;
    }

    public void setImportedId(String importedId) {
        this.importedId = importedId;
    }

    public String getWithConditionRef() {
        return withConditionRef;
    }

    public void setWithConditionRef(String withConditionRef) {
        this.withConditionRef = withConditionRef;
    }

    public Boolean getWithConditionRefExternal() {
        return withConditionRefExternal;
    }

    public void setWithConditionRefExternal(Boolean withConditionRefExternal) {
        this.withConditionRefExternal = withConditionRefExternal;
    }
}
