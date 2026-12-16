package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Embeddable
public class AdditionalPropertyOfDay {

    @Column(name = "days_of_week")
    private String daysOfWeek;

    @Column(name = "holiday_types")
    private String holidayTypes;

    @Embedded
    private PropertyOfDayCriteria criteria;

    public AdditionalPropertyOfDay() {
    }

    public static AdditionalPropertyOfDay of(List<DayOfWeekEnumeration> daysOfWeek, List<HolidayTypeEnumeration> holidayTypes) {
        AdditionalPropertyOfDay criteria = new AdditionalPropertyOfDay();
        criteria.daysOfWeek = join(daysOfWeek, DayOfWeekEnumeration::value);
        criteria.holidayTypes = join(holidayTypes, HolidayTypeEnumeration::value);
        return criteria;
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(String daysOfWeek) {
        this.daysOfWeek = daysOfWeek;
    }

    public String getHolidayTypes() {
        return holidayTypes;
    }

    public void setHolidayTypes(String holidayTypes) {
        this.holidayTypes = holidayTypes;
    }

    public List<DayOfWeekEnumeration> daysOfWeekList() {
        return split(daysOfWeek, DayOfWeekEnumeration::fromValue);
    }

    public List<HolidayTypeEnumeration> holidayTypesList() {
        return split(holidayTypes, HolidayTypeEnumeration::fromValue);
    }

    private static <T> String join(List<T> values, Function<T, String> toValue) {
        return values == null || values.isEmpty() ? null : values.stream().map(toValue).collect(Collectors.joining(" "));
    }

    private static <T> List<T> split(String values, Function<String, T> fromValue) {
        return StringUtils.isBlank(values) ? List.of() : Arrays.stream(values.trim().split("\\s+")).map(fromValue).toList();
    }

    public PropertyOfDayCriteria getCriteria() {
        return criteria;
    }

    public void setCriteria(PropertyOfDayCriteria criteria) {
        this.criteria = criteria;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AdditionalPropertyOfDay that)) return false;
        return Objects.equals(daysOfWeek, that.daysOfWeek) && Objects.equals(holidayTypes, that.holidayTypes)
                && Objects.equals(criteria, that.criteria);
    }

    @Override
    public int hashCode() {
        return Objects.hash(daysOfWeek, holidayTypes, criteria);
    }

    @Override
    public String toString() {
        return daysOfWeek + "/" + holidayTypes + "/" + criteria;
    }
}
