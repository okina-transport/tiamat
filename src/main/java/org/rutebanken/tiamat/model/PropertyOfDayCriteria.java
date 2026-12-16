package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.Objects;
import java.util.stream.Stream;

@Embeddable
public class PropertyOfDayCriteria {

    @Column(name = "property_name")
    private String name;

    @Column(name = "property_description", length = 4000)
    private String description;

    @Column(name = "weeks_of_month")
    private String weeksOfMonth;

    @Column(name = "month_of_year")
    private String monthOfYear;

    @Column(name = "day_of_month")
    private String dayOfMonth;

    @Column(name = "day_of_year")
    private String dayOfYear;

    @Column(name = "country_ref")
    private String countryRef;

    @Column(name = "seasons")
    private String seasons;

    @Column(name = "tides")
    private String tides;

    @Column(name = "day_event")
    private String dayEvent;

    @Column(name = "crowding")
    private String crowding;

    public boolean isEmpty() {
        return Stream.of(name, description, weeksOfMonth, monthOfYear, dayOfMonth, dayOfYear, countryRef, seasons, tides, dayEvent, crowding)
                .allMatch(Objects::isNull);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getWeeksOfMonth() {
        return weeksOfMonth;
    }

    public void setWeeksOfMonth(String weeksOfMonth) {
        this.weeksOfMonth = weeksOfMonth;
    }

    public String getMonthOfYear() {
        return monthOfYear;
    }

    public void setMonthOfYear(String monthOfYear) {
        this.monthOfYear = monthOfYear;
    }

    public String getDayOfMonth() {
        return dayOfMonth;
    }

    public void setDayOfMonth(String dayOfMonth) {
        this.dayOfMonth = dayOfMonth;
    }

    public String getDayOfYear() {
        return dayOfYear;
    }

    public void setDayOfYear(String dayOfYear) {
        this.dayOfYear = dayOfYear;
    }

    public String getCountryRef() {
        return countryRef;
    }

    public void setCountryRef(String countryRef) {
        this.countryRef = countryRef;
    }

    public String getSeasons() {
        return seasons;
    }

    public void setSeasons(String seasons) {
        this.seasons = seasons;
    }

    public String getTides() {
        return tides;
    }

    public void setTides(String tides) {
        this.tides = tides;
    }

    public String getDayEvent() {
        return dayEvent;
    }

    public void setDayEvent(String dayEvent) {
        this.dayEvent = dayEvent;
    }

    public String getCrowding() {
        return crowding;
    }

    public void setCrowding(String crowding) {
        this.crowding = crowding;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PropertyOfDayCriteria that)) return false;
        return Objects.equals(name, that.name) && Objects.equals(description, that.description)
                && Objects.equals(weeksOfMonth, that.weeksOfMonth) && Objects.equals(monthOfYear, that.monthOfYear)
                && Objects.equals(dayOfMonth, that.dayOfMonth) && Objects.equals(dayOfYear, that.dayOfYear)
                && Objects.equals(countryRef, that.countryRef) && Objects.equals(seasons, that.seasons)
                && Objects.equals(tides, that.tides) && Objects.equals(dayEvent, that.dayEvent)
                && Objects.equals(crowding, that.crowding);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, description, weeksOfMonth, monthOfYear, dayOfMonth, dayOfYear, countryRef, seasons, tides, dayEvent, crowding);
    }

    @Override
    public String toString() {
        return String.join(";", Stream.of(name, description, weeksOfMonth, monthOfYear, dayOfMonth, dayOfYear, countryRef,
                seasons, tides, dayEvent, crowding).map(String::valueOf).toList());
    }
}
