package com.pgmanagement.resident.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.domain.IdProofType;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentHistory;
import com.pgmanagement.resident.domain.ResidentHistoryRepository;
import com.pgmanagement.resident.domain.ResidentRepository;
import com.pgmanagement.resident.domain.ResidentStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Resident profiles, the active list, and history. Stay changes go through CheckInService and CheckOutService. */
@Service
public class ResidentService {

    public record Profile(String firstName, String lastName, String phone, String email,
                          String emergencyContactName, String emergencyContactPhone) {
    }

    public record ResidentPage(List<Resident> content, long total) {
    }

    private final ResidentRepository residents;
    private final ResidentHistoryRepository history;
    private final MongoTemplate mongo;

    public ResidentService(ResidentRepository residents, ResidentHistoryRepository history, MongoTemplate mongo) {
        this.residents = residents;
        this.history = history;
        this.mongo = mongo;
    }

    @Transactional
    public Resident register(Profile profile, IdProofType idProofType, String idNumber, String actor) {
        Resident resident = residents.save(new Resident(
                profile.firstName().trim(), profile.lastName().trim(), profile.phone().trim(),
                blankToNull(profile.email()), idProofType, Resident.mask(idNumber),
                blankToNull(profile.emergencyContactName()), blankToNull(profile.emergencyContactPhone())));
        history.save(new ResidentHistory(resident.getId(), "REGISTERED", Instant.now(), actor, null));
        return resident;
    }

    @Transactional
    public Resident update(String residentId, Profile profile, String actor) {
        Resident resident = get(residentId);
        resident.updateProfile(profile.firstName().trim(), profile.lastName().trim(), profile.phone().trim(),
                blankToNull(profile.email()), blankToNull(profile.emergencyContactName()),
                blankToNull(profile.emergencyContactPhone()));
        Resident saved = residents.save(resident);
        history.save(new ResidentHistory(residentId, "PROFILE_UPDATED", Instant.now(), actor, null));
        return saved;
    }

    public Resident get(String residentId) {
        return residents.findById(residentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Resident not found"));
    }

    public ResidentPage list(ResidentStatus status, int page, int size) {
        Criteria criteria = new Criteria();
        if (status != null) {
            criteria = Criteria.where("status").is(status);
        }
        Query countQuery = new Query(criteria);
        Query pageQuery = new Query(criteria).with(PageRequest.of(page, size, Sort.by("lastName", "firstName")));
        return new ResidentPage(
                mongo.find(pageQuery, Resident.class),
                mongo.count(countQuery, Resident.class));
    }

    public List<ResidentHistory> historyOf(String residentId) {
        get(residentId);
        return history.findByResidentIdOrderByAtDesc(residentId);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
