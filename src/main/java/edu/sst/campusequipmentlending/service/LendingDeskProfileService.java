package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.dto.LendingDeskProfileCreateRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfilePatchRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfileReplaceRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfileResponse;
import edu.sst.campusequipmentlending.entity.LendingDeskProfile;
import edu.sst.campusequipmentlending.repository.LendingDeskProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

@Service
public class LendingDeskProfileService {

    private final LendingDeskProfileRepository profileRepository;

    public LendingDeskProfileService(LendingDeskProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Transactional
    public LendingDeskProfileResponse create(LendingDeskProfileCreateRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        ensureEmailAvailable(normalizedEmail, null);

        LendingDeskProfile profile = new LendingDeskProfile();
        profile.setDeskName(request.deskName().trim());
        profile.setEmail(normalizedEmail);
        profile.setEquipmentSummary(trimOrNull(request.equipmentSummary()));
        profile.setTags(TagNormalizer.normalizeTags(request.tags()));

        return toResponse(profileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public List<LendingDeskProfileResponse> findAll() {
        return profileRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LendingDeskProfileResponse findById(Long id) {
        return toResponse(getEntityOrThrow(id));
    }

    @Transactional
    public LendingDeskProfileResponse replace(Long id, LendingDeskProfileReplaceRequest request) {
        LendingDeskProfile profile = getEntityOrThrow(id);
        String normalizedEmail = normalizeEmail(request.email());
        ensureEmailAvailable(normalizedEmail, id);

        profile.setDeskName(request.deskName().trim());
        profile.setEmail(normalizedEmail);
        profile.setEquipmentSummary(trimOrNull(request.equipmentSummary()));
        profile.setTags(TagNormalizer.normalizeTags(request.tags()));

        return toResponse(profileRepository.save(profile));
    }

    @Transactional
    public LendingDeskProfileResponse patch(Long id, LendingDeskProfilePatchRequest request) {
        LendingDeskProfile profile = getEntityOrThrow(id);

        if (request.deskName() != null) {
            if (request.deskName().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Desk name must not be blank");
            }
            profile.setDeskName(request.deskName().trim());
        }
        if (request.email() != null) {
            if (request.email().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contact email must not be blank");
            }
            String normalizedEmail = normalizeEmail(request.email());
            ensureEmailAvailable(normalizedEmail, id);
            profile.setEmail(normalizedEmail);
        }
        if (request.equipmentSummary() != null) {
            profile.setEquipmentSummary(request.equipmentSummary().trim());
        }
        if (request.tags() != null) {
            profile.setTags(TagNormalizer.normalizeTags(request.tags()));
        }

        return toResponse(profileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public List<LendingDeskProfileResponse> searchByTag(String tag) {
        String normalizedTag = TagNormalizer.normalizeSingleTag(tag);
        return profileRepository.findDistinctByTag(normalizedTag).stream()
                .map(this::toResponse)
                .toList();
    }

    private LendingDeskProfile getEntityOrThrow(Long id) {
        return profileRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "LendingDeskProfile not found with id: " + id));
    }

    private void ensureEmailAvailable(String normalizedEmail, Long currentId) {
        profileRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(existing -> {
            if (currentId == null || !existing.getId().equals(currentId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "A lending desk profile already exists with email: " + normalizedEmail);
            }
        });
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null ? null : value.trim();
    }

    private LendingDeskProfileResponse toResponse(LendingDeskProfile profile) {
        return new LendingDeskProfileResponse(
                profile.getId(),
                profile.getDeskName(),
                profile.getEmail(),
                profile.getEquipmentSummary(),
                new LinkedHashSet<>(profile.getTags()),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
