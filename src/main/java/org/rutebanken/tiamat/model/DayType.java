package org.rutebanken.tiamat.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import javax.xml.datatype.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


@Entity
public class DayType extends EntityInVersionStructure{

    @ElementCollection(targetClass = DayOfWeekEnumeration.class, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @Enumerated(EnumType.STRING)
    private List<DayOfWeekEnumeration> daysOfWeek = new ArrayList<>();

    @ElementCollection(targetClass = HolidayTypeEnumeration.class, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @Enumerated(EnumType.STRING)
    private List<HolidayTypeEnumeration> holidayTypes = new ArrayList<>();


    @OneToMany(cascade = CascadeType.ALL)
    private Set<TimeBand> timeBand = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "day_type_additional_properties", joinColumns = @JoinColumn(name = "day_type_id"))
    @OrderColumn(name = "property_order")
    private List<AdditionalPropertyOfDay> additionalPropertiesOfDay = new ArrayList<>();

    @Embedded
    private PropertyOfDayCriteria firstPropertyOfDayCriteria;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "value", column = @Column(name = "name_value")),
            @AttributeOverride(name = "lang", column = @Column(name = "name_lang", length = 5))
    })
    private EmbeddableMultilingualString name;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "value", column = @Column(name = "description_value", length = 4000)),
            @AttributeOverride(name = "lang", column = @Column(name = "description_lang", length = 5))
    })
    private EmbeddableMultilingualString description;

    private LocalTime earliestTime;

    @Convert(converter = XmlDurationAttributeConverter.class)
    private Duration dayLength;

    public List<DayOfWeekEnumeration> getDaysOfWeek() {
        return this.daysOfWeek;
    }

    public void setDaysOfWeek(List<DayOfWeekEnumeration> value) {
        this.daysOfWeek = value == null ? new ArrayList<>() : new ArrayList<>(value);
    }

    public List<HolidayTypeEnumeration> getHolidayTypes() {
        return this.holidayTypes;
    }

    public void setHolidayTypes(List<HolidayTypeEnumeration> value) {
        this.holidayTypes = value == null ? new ArrayList<>() : new ArrayList<>(value);
    }

    public Set<TimeBand> getTimeBand() {
        return this.timeBand;
    }

    public void setTimeBand(Set<TimeBand> value) {
        this.timeBand = value;
    }



    public LocalTime getEarliestTime() {
        return earliestTime;
    }

    public void setEarliestTime(LocalTime earliestTime) {
        this.earliestTime = earliestTime;
    }

    public Duration getDayLength() {
        return dayLength;
    }

    public void setDayLength(Duration dayLength) {
        this.dayLength = dayLength;
    }

    public List<AdditionalPropertyOfDay> getAdditionalPropertiesOfDay() {
        if (additionalPropertiesOfDay == null) {
            additionalPropertiesOfDay = new ArrayList<>();
        }
        return additionalPropertiesOfDay;
    }

    public void setAdditionalPropertiesOfDay(List<AdditionalPropertyOfDay> additionalPropertiesOfDay) {
        this.additionalPropertiesOfDay = additionalPropertiesOfDay;
    }

    public EmbeddableMultilingualString getName() {
        return name;
    }

    public void setName(EmbeddableMultilingualString name) {
        this.name = name;
    }

    public EmbeddableMultilingualString getDescription() {
        return description;
    }

    public void setDescription(EmbeddableMultilingualString description) {
        this.description = description;
    }

    public PropertyOfDayCriteria getFirstPropertyOfDayCriteria() {
        return firstPropertyOfDayCriteria;
    }

    public void setFirstPropertyOfDayCriteria(PropertyOfDayCriteria firstPropertyOfDayCriteria) {
        this.firstPropertyOfDayCriteria = firstPropertyOfDayCriteria;
    }
}
