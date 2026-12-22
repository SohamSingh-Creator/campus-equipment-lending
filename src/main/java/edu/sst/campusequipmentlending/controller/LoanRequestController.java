package edu.sst.campusequipmentlending.controller;

import edu.sst.campusequipmentlending.dto.LoanDecisionRequest;
import edu.sst.campusequipmentlending.dto.LoanRequestCreateRequest;
import edu.sst.campusequipmentlending.dto.LoanRequestResponse;
import edu.sst.campusequipmentlending.entity.LoanStatus;
import edu.sst.campusequipmentlending.security.AuthenticatedUser;
import edu.sst.campusequipmentlending.service.LoanRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/loans")
public class LoanRequestController {

    private final LoanRequestService service;

    public LoanRequestController(LoanRequestService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<LoanRequestResponse> create(
            @Valid @RequestBody LoanRequestCreateRequest body,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(body, currentUser));
    }

    @GetMapping
    public ResponseEntity<List<LoanRequestResponse>> findAll(
            @RequestParam(required = false) LoanStatus status,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.findAllForUser(currentUser, status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<LoanRequestResponse> findById(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.findById(id, currentUser));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LoanRequestResponse> approve(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid LoanDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.approve(id, currentUser, body));
    }

    @PostMapping("/{id}/decline")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LoanRequestResponse> decline(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid LoanDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.decline(id, currentUser, body));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<LoanRequestResponse> cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.cancel(id, currentUser));
    }

    @PostMapping("/{id}/pickup")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LoanRequestResponse> pickup(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid LoanDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.recordPickup(id, currentUser, body));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LoanRequestResponse> recordReturn(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid LoanDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(service.recordReturn(id, currentUser, body));
    }
}
