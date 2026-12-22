package edu.sst.campusequipmentlending.controller;

import edu.sst.campusequipmentlending.dto.LendingDeskProfileCreateRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfilePatchRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfileReplaceRequest;
import edu.sst.campusequipmentlending.dto.LendingDeskProfileResponse;
import edu.sst.campusequipmentlending.service.LendingDeskProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/profiles")
public class LendingDeskProfileController {

    private final LendingDeskProfileService profileService;

    public LendingDeskProfileController(LendingDeskProfileService profileService) {
        this.profileService = profileService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LendingDeskProfileResponse> create(@Valid @RequestBody LendingDeskProfileCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(profileService.create(req));
    }

    @GetMapping
    public ResponseEntity<List<LendingDeskProfileResponse>> findAll() {
        return ResponseEntity.ok(profileService.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<LendingDeskProfileResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(profileService.findById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LendingDeskProfileResponse> replace(
            @PathVariable Long id,
            @Valid @RequestBody LendingDeskProfileReplaceRequest req
    ) {
        return ResponseEntity.ok(profileService.replace(id, req));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LendingDeskProfileResponse> patch(
            @PathVariable Long id,
            @Valid @RequestBody LendingDeskProfilePatchRequest req
    ) {
        return ResponseEntity.ok(profileService.patch(id, req));
    }

    @GetMapping("/search")
    public ResponseEntity<List<LendingDeskProfileResponse>> searchByTag(@RequestParam String tag) {
        return ResponseEntity.ok(profileService.searchByTag(tag));
    }
}
