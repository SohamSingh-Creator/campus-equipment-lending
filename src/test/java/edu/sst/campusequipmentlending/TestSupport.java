package edu.sst.campusequipmentlending;

import edu.sst.campusequipmentlending.entity.Role;
import edu.sst.campusequipmentlending.entity.UserAccount;
import edu.sst.campusequipmentlending.repository.CategoryRepository;
import edu.sst.campusequipmentlending.repository.EquipmentItemRepository;
import edu.sst.campusequipmentlending.repository.LendingDeskProfileRepository;
import edu.sst.campusequipmentlending.repository.LoanRequestRepository;
import edu.sst.campusequipmentlending.repository.NotificationRepository;
import edu.sst.campusequipmentlending.repository.UserAccountRepository;
import edu.sst.campusequipmentlending.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class TestSupport {

    private final NotificationRepository notificationRepository;
    private final LoanRequestRepository loanRequestRepository;
    private final EquipmentItemRepository equipmentItemRepository;
    private final LendingDeskProfileRepository profileRepository;
    private final CategoryRepository categoryRepository;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public TestSupport(
            NotificationRepository notificationRepository,
            LoanRequestRepository loanRequestRepository,
            EquipmentItemRepository equipmentItemRepository,
            LendingDeskProfileRepository profileRepository,
            CategoryRepository categoryRepository,
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.notificationRepository = notificationRepository;
        this.loanRequestRepository = loanRequestRepository;
        this.equipmentItemRepository = equipmentItemRepository;
        this.profileRepository = profileRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public void resetDatabase() {
        notificationRepository.deleteAll();
        loanRequestRepository.deleteAll();
        equipmentItemRepository.deleteAll();
        profileRepository.deleteAll();
        categoryRepository.deleteAll();
        userRepository.deleteAll();
    }

    public UserAccount createUser(String fullName, String email, String password, Role role) {
        UserAccount user = new UserAccount();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        return userRepository.save(user);
    }

    public String bearerFor(UserAccount user) {
        return "Bearer " + jwtService.generateToken(user);
    }
}
