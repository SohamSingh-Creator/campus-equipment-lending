package edu.sst.campusequipmentlending.config;

import edu.sst.campusequipmentlending.entity.Category;
import edu.sst.campusequipmentlending.entity.EquipmentItem;
import edu.sst.campusequipmentlending.entity.LendingDeskProfile;
import edu.sst.campusequipmentlending.entity.Role;
import edu.sst.campusequipmentlending.entity.UserAccount;
import edu.sst.campusequipmentlending.repository.CategoryRepository;
import edu.sst.campusequipmentlending.repository.EquipmentItemRepository;
import edu.sst.campusequipmentlending.repository.LendingDeskProfileRepository;
import edu.sst.campusequipmentlending.repository.UserAccountRepository;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserAccountRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final LendingDeskProfileRepository profileRepository;
    private final EquipmentItemRepository itemRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(
            UserAccountRepository userRepository,
            CategoryRepository categoryRepository,
            LendingDeskProfileRepository profileRepository,
            EquipmentItemRepository itemRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.profileRepository = profileRepository;
        this.itemRepository = itemRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureUser("Maya Patel", "staff1@campus.test", "StaffPass123!", Role.STAFF);
        ensureUser("Devon Brooks", "staff2@campus.test", "StaffPass123!", Role.STAFF);
        ensureUser("Alice Nguyen", "alice@campus.test", "StudentPass123!", Role.STUDENT);
        ensureUser("Bob Hernandez", "bob@campus.test", "StudentPass123!", Role.STUDENT);

        Category cameras = ensureCategory("Cameras", "Mirrorless cameras, lenses, and camera kits");
        Category microphones = ensureCategory("Microphones", "Shotgun, wireless, and studio audio recorders");
        Category toolkits = ensureCategory("Toolkits", "Electronics, repair, and prototyping kits");

        LendingDeskProfile mediaDesk = ensureProfile(
                "Media Lab Lending Desk",
                "media-desk@example.test",
                "Camera and audio equipment",
                Set.of("media")
        );
        LendingDeskProfile makerDesk = ensureProfile(
                "Maker Studio Desk",
                "maker-desk@example.test",
                "Hardware, soldering, and electronics toolkits",
                Set.of("hardware", "toolkit")
        );

        ensureItem(
                "Camera CAM-014",
                "CAM-014",
                "Mirrorless camera kit with battery and bag",
                Set.of("camera"),
                mediaDesk,
                cameras,
                false
        );
        ensureItem(
                "Shotgun Mic MIC-007",
                "MIC-007",
                "Directional shotgun microphone with wind muff and XLR cable",
                Set.of("microphone", "audio"),
                mediaDesk,
                microphones,
                false
        );
        ensureItem(
                "Electronics Toolkit TK-003",
                "TK-003",
                "Multimeter, wire strippers, breadboard, and jumper kit",
                Set.of("toolkit", "electronics"),
                makerDesk,
                toolkits,
                false
        );
        ensureItem(
                "Retired DSLR CAM-001",
                "CAM-001",
                "Legacy DSLR body kept for historical loan records only",
                Set.of("camera"),
                mediaDesk,
                cameras,
                true
        );

        log.info("Sample data initialization complete.");
    }

    private void ensureUser(String fullName, String email, String rawPassword, Role role) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        UserAccount user = new UserAccount();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        userRepository.save(user);
    }

    private Category ensureCategory(String name, String description) {
        return categoryRepository.findByNameIgnoreCase(name).orElseGet(() -> {
            Category category = new Category();
            category.setName(name);
            category.setDescription(description);
            return categoryRepository.save(category);
        });
    }

    private LendingDeskProfile ensureProfile(String deskName, String email, String summary, Set<String> tags) {
        return profileRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            LendingDeskProfile profile = new LendingDeskProfile();
            profile.setDeskName(deskName);
            profile.setEmail(email);
            profile.setEquipmentSummary(summary);
            profile.setTags(tags);
            return profileRepository.save(profile);
        });
    }

    private void ensureItem(
            String assetName,
            String assetTag,
            String description,
            Set<String> tags,
            LendingDeskProfile owner,
            Category category,
            boolean retired
    ) {
        if (itemRepository.existsByAssetTagIgnoreCase(assetTag)) {
            return;
        }
        EquipmentItem item = new EquipmentItem();
        item.setAssetName(assetName);
        item.setAssetTag(assetTag);
        item.setDescription(description);
        item.setTags(tags);
        item.setOwner(owner);
        item.setCategory(category);
        item.setRetired(retired);
        itemRepository.save(item);
    }
}
