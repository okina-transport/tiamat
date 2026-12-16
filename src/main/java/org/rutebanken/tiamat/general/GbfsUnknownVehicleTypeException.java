package org.rutebanken.tiamat.general;

import org.rutebanken.tiamat.model.job.AnalyzeImportErrorType;
import org.rutebanken.tiamat.model.job.JobError;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Raised when stations of a GBFS feed reference vehicle types (vehicle_types_capacity or vehicle_docks_capacity) which
 * are not in vehicle_types.json, or when vehicle_types.json is missing or was ignored because of its errors. The whole
 * import is cancelled. Each reference is exposed as a job error through {@link #toJobErrors()}.
 */
public class GbfsUnknownVehicleTypeException extends AnalyzeImportException {

    /**
     * @param stationId     id of the station, null when it has none
     * @param position      position of the station in station_information.json, from 1
     * @param field         field holding the reference (vehicle_types_capacity or vehicle_docks_capacity)
     * @param vehicleTypeId the unknown vehicle_type_id
     */
    public record UnknownVehicleType(String stationId, int position, String field, String vehicleTypeId) {
    }

    private final String file;
    private final List<UnknownVehicleType> unknownVehicleTypes;

    public GbfsUnknownVehicleTypeException(String file, List<UnknownVehicleType> unknownVehicleTypes) {
        super(AnalyzeImportErrorType.UNKNOWN_VEHICLE_TYPE, "Vehicle type(s) not found in vehicle_types.json: "
                + unknownVehicleTypes.stream().map(GbfsUnknownVehicleTypeException::describe).collect(Collectors.joining(", ")));
        this.file = file;
        this.unknownVehicleTypes = List.copyOf(unknownVehicleTypes);
    }

    public List<UnknownVehicleType> getUnknownVehicleTypes() {
        return unknownVehicleTypes;
    }

    /**
     * @return one UNKNOWN_VEHICLE_TYPE job error per reference, giving the file, the station (its id, or its position
     * when it has no id), the field and the vehicle type id
     */
    public List<JobError> toJobErrors() {
        return unknownVehicleTypes.stream().map(this::toJobError).toList();
    }

    private JobError toJobError(UnknownVehicleType unknown) {
        JobError error = JobError.error(AnalyzeImportErrorType.UNKNOWN_VEHICLE_TYPE)
                .withParam("file", file)
                .withParam("entity", "station");
        if (unknown.stationId() != null) {
            error.withParam("entityId", unknown.stationId());
        } else {
            error.withParam("position", String.valueOf(unknown.position()));
        }
        return error.withParam("field", unknown.field())
                .withParam("vehicleTypeId", unknown.vehicleTypeId());
    }

    private static String describe(UnknownVehicleType unknown) {
        String station = unknown.stationId() != null ? unknown.stationId() : "#" + unknown.position();
        return "station " + station + " " + unknown.field() + " " + unknown.vehicleTypeId();
    }
}
