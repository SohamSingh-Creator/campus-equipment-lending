package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.dto.EquipmentItemCreateRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemPatchRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemReplaceRequest;
import edu.sst.campusequipmentlending.dto.EquipmentItemResponse;
import edu.sst.campusequipmentlending.entity.Category;
import edu.sst.campusequipmentlending.entity.EquipmentItem;
import edu.sst.campusequipmentlending.entity.LendingDeskProfile;
import edu.sst.campusequipmentlending.entity.LoanRequest;
import edu.sst.campusequipmentlending.entity.LoanStatus;
import edu.sst.campusequipmentlending.exception.BadRequestException;
import edu.sst.campusequipmentlending.exception.ConflictException;
import edu.sst.campusequipmentlending.exception.ResourceNotFoundException;
import edu.sst.campusequipmentlending.repository.CategoryRepository;
import edu.sst.campusequipmentlending.repository.EquipmentItemRepository;
import edu.sst.campusequipmentlending.repository.LendingDeskProfileRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.core.io.Resource;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class EquipmentItemService {

    private final EquipmentItemRepository itemRepository;
    private final LendingDeskProfileRepository profileRepository;
    private final CategoryRepository categoryRepository;
    private final FileStorageService fileStorageService;

    public EquipmentItemService(
            EquipmentItemRepository itemRepository,
            LendingDeskProfileRepository profileRepository,
            CategoryRepository categoryRepository,
            FileStorageService fileStorageService
    ) {
        this.itemRepository = itemRepository;
        this.profileRepository = profileRepository;
        this.categoryRepository = categoryRepository;
        this.fileStorageService = fileStorageService;
    }

    @Transactional
    public EquipmentItemResponse create(EquipmentItemCreateRequest request) {
        LendingDeskProfile owner = getOwnerOrThrow(request.ownerId());
        Category category = resolveCategory(request.categoryId());
        String assetTag = resolveAssetTagForCreate(request.assetTag());

        EquipmentItem item = new EquipmentItem();
        item.setAssetName(request.assetName().trim());
        item.setAssetTag(assetTag);
        item.setDescription(trimOrNull(request.description()));
        item.setTags(TagNormalizer.normalizeTags(request.tags()));
        item.setOwner(owner);
        item.setCategory(category);
        item.setRetired(false);

        return toResponse(itemRepository.save(item));
    }

    @Transactional(readOnly = true)
    public List<EquipmentItemResponse> findAll() {
        return itemRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EquipmentItemResponse> searchCatalog(
            Long categoryId,
            String tag,
            String queryText,
            LocalDate startDate,
            LocalDate endDate,
            Boolean includeRetired
    ) {
        if ((startDate == null) != (endDate == null)) {
            throw new BadRequestException("Both startDate and endDate must be provided together");
        }
        if (startDate != null && endDate.isBefore(startDate)) {
            throw new BadRequestException("endDate must not be before startDate");
        }

        String normalizedTag = (tag != null && !tag.isBlank()) ? TagNormalizer.normalizeSingleTag(tag) : null;
        String normalizedQuery = (queryText != null && !queryText.isBlank())
                ? queryText.trim().toLowerCase(Locale.ROOT)
                : null;
        boolean excludeRetired = (startDate != null) || Boolean.FALSE.equals(includeRetired);

        Specification<EquipmentItem> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cq != null) {
                cq.distinct(true);
            }

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (normalizedTag != null) {
                Join<EquipmentItem, String> tagJoin = root.join("tags");
                predicates.add(cb.equal(cb.lower(tagJoin), normalizedTag));
            }
            if (normalizedQuery != null) {
                String pattern = "%" + normalizedQuery + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("assetName")), pattern),
                        cb.like(cb.lower(root.get("assetTag")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            if (excludeRetired) {
                predicates.add(cb.isFalse(root.get("retired")));
            }
            if (startDate != null && cq != null) {
                Subquery<Long> overlapSubquery = cq.subquery(Long.class);
                Root<LoanRequest> loanRoot = overlapSubquery.from(LoanRequest.class);
                overlapSubquery.select(loanRoot.get("id"))
                        .where(
                                cb.equal(loanRoot.get("item").get("id"), root.get("id")),
                                loanRoot.get("status").in(LoanStatus.APPROVED, LoanStatus.CHECKED_OUT),
                                cb.lessThanOrEqualTo(loanRoot.get("startDate"), endDate),
                                cb.greaterThanOrEqualTo(loanRoot.get("endDate"), startDate)
                        );
                predicates.add(cb.not(cb.exists(overlapSubquery)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return itemRepository.findAll(spec).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public EquipmentItemResponse findById(Long id) {
        return toResponse(getItemOrThrow(id));
    }

    @Transactional
    public EquipmentItemResponse replace(Long id, EquipmentItemReplaceRequest request) {
        EquipmentItem item = getItemOrThrow(id);
        LendingDeskProfile owner = getOwnerOrThrow(request.ownerId());
        Category category = resolveCategory(request.categoryId());

        item.setAssetName(request.assetName().trim());
        if (request.assetTag() != null) {
            if (request.assetTag().isBlank()) {
                throw new BadRequestException("Asset tag must not be blank");
            }
            String normalizedTag = normalizeAssetTag(request.assetTag());
            ensureAssetTagAvailable(normalizedTag, id);
            item.setAssetTag(normalizedTag);
        }
        item.setDescription(trimOrNull(request.description()));
        item.setTags(TagNormalizer.normalizeTags(request.tags()));
        item.setOwner(owner);
        item.setCategory(category);
        if (request.retired() != null) {
            item.setRetired(request.retired());
        }

        return toResponse(itemRepository.save(item));
    }

    @Transactional
    public EquipmentItemResponse patch(Long id, EquipmentItemPatchRequest request) {
        EquipmentItem item = getItemOrThrow(id);

        if (request.assetName() != null) {
            if (request.assetName().isBlank()) {
                throw new BadRequestException("Asset name must not be blank");
            }
            item.setAssetName(request.assetName().trim());
        }
        if (request.assetTag() != null) {
            if (request.assetTag().isBlank()) {
                throw new BadRequestException("Asset tag must not be blank");
            }
            String normalizedTag = normalizeAssetTag(request.assetTag());
            ensureAssetTagAvailable(normalizedTag, id);
            item.setAssetTag(normalizedTag);
        }
        if (request.description() != null) {
            item.setDescription(request.description().trim());
        }
        if (request.tags() != null) {
            item.setTags(TagNormalizer.normalizeTags(request.tags()));
        }
        if (request.ownerId() != null) {
            item.setOwner(getOwnerOrThrow(request.ownerId()));
        }
        if (request.categoryId() != null) {
            item.setCategory(resolveCategory(request.categoryId()));
        }
        if (request.retired() != null) {
            item.setRetired(request.retired());
        }

        return toResponse(itemRepository.save(item));
    }

    @Transactional(readOnly = true)
    public List<EquipmentItemResponse> searchByTag(String tag) {
        String normalizedTag = TagNormalizer.normalizeSingleTag(tag);
        return itemRepository.findDistinctByTag(normalizedTag).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EquipmentItemResponse> findByOwnerId(Long ownerId) {
        if (!profileRepository.existsById(ownerId)) {
            throw new ResourceNotFoundException("LendingDeskProfile not found with id: " + ownerId);
        }
        return itemRepository.findByOwner_Id(ownerId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public EquipmentItemResponse retire(Long id) {
        EquipmentItem item = getItemOrThrow(id);
        item.setRetired(true);
        return toResponse(itemRepository.save(item));
    }

    @Transactional
    public EquipmentItemResponse uploadImage(Long id, MultipartFile file) {
        EquipmentItem item = getItemOrThrow(id);
        FileStorageService.StoredImage stored = fileStorageService.storeImage(file);
        String oldPath = item.getImagePath();
        item.setImagePath(stored.filename());
        item.setImageContentType(stored.contentType());
        EquipmentItem saved = itemRepository.save(item);
        if (oldPath != null && !oldPath.equals(stored.filename())) {
            fileStorageService.deleteQuietly(oldPath);
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public LoadedImage loadImage(Long id) {
        EquipmentItem item = getItemOrThrow(id);
        if (item.getImagePath() == null) {
            throw new ResourceNotFoundException("No image uploaded for equipment item id: " + id);
        }
        Resource resource = fileStorageService.loadImage(item.getImagePath());
        String contentType = item.getImageContentType() != null ? item.getImageContentType() : "application/octet-stream";
        return new LoadedImage(resource, contentType);
    }

    private EquipmentItem getItemOrThrow(Long id) {
        return itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentItem not found with id: " + id));
    }

    private LendingDeskProfile getOwnerOrThrow(Long ownerId) {
        return profileRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("LendingDeskProfile not found with id: " + ownerId));
    }

    private Category resolveCategory(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + categoryId));
    }

    private String resolveAssetTagForCreate(String rawTag) {
        if (rawTag == null || rawTag.isBlank()) {
            return "ITEM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }
        String normalized = normalizeAssetTag(rawTag);
        ensureAssetTagAvailable(normalized, null);
        return normalized;
    }

    private String normalizeAssetTag(String tag) {
        return tag.trim().toUpperCase(Locale.ROOT);
    }

    private void ensureAssetTagAvailable(String normalizedTag, Long currentId) {
        itemRepository.findByAssetTagIgnoreCase(normalizedTag).ifPresent(existing -> {
            if (currentId == null || !existing.getId().equals(currentId)) {
                throw new ConflictException("An equipment item already exists with asset tag: " + normalizedTag);
            }
        });
    }

    private String trimOrNull(String value) {
        return value == null ? null : value.trim();
    }

    private EquipmentItemResponse toResponse(EquipmentItem item) {
        boolean hasImage = item.getImagePath() != null && !item.getImagePath().isBlank();
        return new EquipmentItemResponse(
                item.getId(),
                item.getAssetName(),
                item.getAssetTag(),
                item.getDescription(),
                new LinkedHashSet<>(item.getTags()),
                item.getOwner().getId(),
                item.getOwner().getDeskName(),
                item.getCategory() != null ? item.getCategory().getId() : null,
                item.getCategory() != null ? item.getCategory().getName() : null,
                item.isRetired(),
                hasImage,
                hasImage ? "/api/listings/" + item.getId() + "/image" : null,
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }

    public record LoadedImage(Resource resource, String contentType) {
    }
}
