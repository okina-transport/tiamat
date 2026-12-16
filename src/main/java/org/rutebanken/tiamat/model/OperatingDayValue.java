package org.rutebanken.tiamat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embeddable;

import javax.xml.datatype.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

@Embeddable
public class OperatingDayValue {

    @Column(name = "calendar_date")
    private LocalDateTime calendarDate;

    @Column(name = "earliest_time")
    private LocalTime earliestTime;

    @Convert(converter = XmlDurationAttributeConverter.class)
    @Column(name = "day_length")
    private Duration dayLength;

    @Column(name = "name")
    private String name;

    public LocalDateTime getCalendarDate() {
        return calendarDate;
    }

    public void setCalendarDate(LocalDateTime calendarDate) {
        this.calendarDate = calendarDate;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OperatingDayValue that)) return false;
        return Objects.equals(calendarDate, that.calendarDate) && Objects.equals(earliestTime, that.earliestTime)
                && Objects.equals(dayLength, that.dayLength) && Objects.equals(name, that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(calendarDate, earliestTime, dayLength, name);
    }

    @Override
    public String toString() {
        return calendarDate + "@" + earliestTime + "+" + dayLength + "/" + name;
    }
}
