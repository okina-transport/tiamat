package org.rutebanken.tiamat.exporter;

public record PostProcessStatusMessage(Long jobId, Status status, String errorMessage) {

    public enum Status {
        COMPLETED,
        FAILED
    }
}
