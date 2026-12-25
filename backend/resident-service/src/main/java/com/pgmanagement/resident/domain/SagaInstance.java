package com.pgmanagement.resident.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * State of one saga run, kept so that an interrupted run can be found and reported.
 * Matches "saga_instances" in resident_db. Index name matches infra/mongo/scripts/init-schema.js.
 */
@Document(collection = "saga_instances")
@CompoundIndex(name = "status_updated", def = "{'status': 1, 'updatedAt': 1}")
public class SagaInstance {

    public enum Type { ASSIGN_AND_CHECK_IN, CHECK_OUT }

    public enum Status { RUNNING, COMPLETED, COMPENSATED, FAILED }

    @Id
    private String id;

    private Type type;
    private String residentId;
    private String bedId;
    private String roomId;
    private String allocationId;
    private String step;
    private Status status;
    private String lastError;
    private Instant updatedAt = Instant.now();

    protected SagaInstance() {
        // for Spring Data
    }

    public SagaInstance(Type type, String residentId, String bedId) {
        this.type = type;
        this.residentId = residentId;
        this.bedId = bedId;
        this.step = "STARTED";
        this.status = Status.RUNNING;
    }

    public void bedAllocated(String roomId, String allocationId) {
        this.roomId = roomId;
        this.allocationId = allocationId;
        this.step = "BED_ALLOCATED";
        touch();
    }

    public void complete() {
        this.status = Status.COMPLETED;
        this.step = "DONE";
        touch();
    }

    /** The bed was released again after a failure. */
    public void compensated(String reason) {
        this.status = Status.COMPENSATED;
        this.lastError = reason;
        touch();
    }

    /** The run ended without a clean outcome. The bed may still need a manual release. */
    public void failed(String reason) {
        this.status = Status.FAILED;
        this.lastError = reason;
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public Type getType() {
        return type;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getBedId() {
        return bedId;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getAllocationId() {
        return allocationId;
    }

    public String getStep() {
        return step;
    }

    public Status getStatus() {
        return status;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
