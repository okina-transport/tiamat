package org.rutebanken.tiamat.rest.graphql.fetchers;

import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.model.DayOfWeekEnumeration;
import org.rutebanken.tiamat.model.TimeBand;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PointOfInterestUpdaterTest {

    @Test
    void parseTimeAcceptsLocalTime() {
        assertEquals(LocalTime.of(9, 30), PointOfInterestUpdater.parseTime("09:30"));
        assertEquals(LocalTime.of(9, 30, 15), PointOfInterestUpdater.parseTime("09:30:15"));
    }

    @Test
    void parseTimeConvertsIsoDateTimeToParisTime() {
        // 4 décembre : UTC+1
        assertEquals(LocalTime.of(10, 44, 14, 616_000_000), PointOfInterestUpdater.parseTime("2026-12-04T09:44:14.616Z"));
        // juillet : UTC+2
        assertEquals(LocalTime.of(11, 0), PointOfInterestUpdater.parseTime("2026-07-01T09:00:00Z"));
    }

    @Test
    void parseTimeReturnsNullForEmptyValue() {
        assertNull(PointOfInterestUpdater.parseTime(null));
        assertNull(PointOfInterestUpdater.parseTime(" "));
    }

    @Test
    void addTimeBandIfCompleteAddsCompleteTimeBand() {
        Set<TimeBand> timeBands = new HashSet<>();
        PointOfInterestUpdater.addTimeBandIfComplete(timeBands, DayOfWeekEnumeration.MONDAY, "09:00", "12:00");
        assertEquals(1, timeBands.size());
        TimeBand timeBand = timeBands.iterator().next();
        assertEquals(LocalTime.of(9, 0), timeBand.getStartTime());
        assertEquals(LocalTime.of(12, 0), timeBand.getEndTime());
    }

    @Test
    void addTimeBandIfCompleteIgnoresEmptyTimeBand() {
        Set<TimeBand> timeBands = new HashSet<>();
        PointOfInterestUpdater.addTimeBandIfComplete(timeBands, DayOfWeekEnumeration.MONDAY, null, " ");
        assertTrue(timeBands.isEmpty());
    }

    @Test
    void addTimeBandIfCompleteRejectsPartialTimeBand() {
        Set<TimeBand> timeBands = new HashSet<>();
        assertThrows(IllegalArgumentException.class,
                () -> PointOfInterestUpdater.addTimeBandIfComplete(timeBands, DayOfWeekEnumeration.MONDAY, "09:00", null));
        assertThrows(IllegalArgumentException.class,
                () -> PointOfInterestUpdater.addTimeBandIfComplete(timeBands, DayOfWeekEnumeration.MONDAY, null, "12:00"));
        assertTrue(timeBands.isEmpty());
    }
}
