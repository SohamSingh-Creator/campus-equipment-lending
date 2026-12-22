package edu.sst.campusequipmentlending.controller;

import edu.sst.campusequipmentlending.dto.EquipmentItemCreateRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemPatchRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemReplaceRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemResponse;
import edu.sst.campusequipmentlending.service.EquipmentItemService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/listings")
public class EquipmentItemController {

    private final EquipmentItemService service;

    public EquipmentItemController(EquipmentItemService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<EquipmentItemResponse> create(@Valid @RequestBody EquipmentItemCreateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(body));
    }

    @GetMapping
    public ResponseEntity<List<EquipmentItemResponse>> findAll(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Boolean includeRetired
    ) {
        if (categoryId == null && tag == null && q == null
                && startDate == null && endDate == null && includeRetired == null) {
            return ResponseEntity.ok(service.findAll());
        }
        return ResponseEntity.ok(service.searchCatalog(categoryId, tag, q, startDate, endDate, includeRetired));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EquipmentItemResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(service.findById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<EquipmentItemResponse> replace(
            @PathVariable Long id,
            @Valid @RequestBody EquipmentItemReplaceRequest body
    ) {
        return ResponseEntity.ok(service.replace(id, body));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<EquipmentItemResponse> patch(
            @PathVariable Long id,
            @Valid @RequestBody EquipmentItemPatchRequest body
    ) {
        return ResponseEntity.ok(service.patch(id, body));
    }

    @GetMapping("/search")
    public ResponseEntity<List<EquipmentItemResponse>> searchByTag(@RequestParam String tag) {
        return ResponseEntity.ok(service.searchByTag(tag));
    }

    @GetMapping("/by-owner/{ownerId}")
    public ResponseEntity<List<EquipmentItemResponse>> findByOwnerId(@PathVariable Long ownerId) {
        return ResponseEntity.ok(service.findByOwnerId(ownerId));
    }

    @PostMapping("/{id}/retire")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<EquipmentItemResponse> retire(@PathVariable Long id) {
        return ResponseEntity.ok(service.retire(id));
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<EquipmentItemResponse> uploadImage(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(service.uploadImage(id, file));
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<Resource> getImage(@PathVariable Long id) {
        var img = service.loadImage(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(img.contentType()))
                .body(img.resource());
    }
}
