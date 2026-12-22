package edu.sst.campusequipmentlending.controller;

import edu.sst.campusequipmentlending.dto.EquipmentItemCreateRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemPatchRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemReplaceRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemResponse;
import edu.sst.campusequipmentlending.service.EquipmentItemService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/listings")
public class EquipmentItemController {

    private final EquipmentItemService service;

    public EquipmentItemController(EquipmentItemService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<EquipmentItemResponse> create(@Valid @RequestBody EquipmentItemCreateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(body));
    }

    @GetMapping
    public ResponseEntity<List<EquipmentItemResponse>> findAll() {
        return ResponseEntity.ok(service.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<EquipmentItemResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(service.findById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EquipmentItemResponse> replace(
            @PathVariable Long id,
            @Valid @RequestBody EquipmentItemReplaceRequest body
    ) {
        return ResponseEntity.ok(service.replace(id, body));
    }

    @PatchMapping("/{id}")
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
}
