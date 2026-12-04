package org.rutebanken.tiamat.rest.graphql.fetchers;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
