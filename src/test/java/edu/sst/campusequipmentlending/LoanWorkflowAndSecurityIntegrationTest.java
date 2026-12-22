package edu.sst.campusequipmentlending;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.sst.campusequipmentlending.entity.Role;
import edu.sst.campusequipmentlending.entity.UserAccount;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoanWorkflowAndSecurityIntegrationTest {

    // Minimal valid 8-byte PNG header + IEND chunk bytes for magic-byte upload test
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestSupport testSupport;

    private String staffBearer;
    private String aliceBearer;
    private String bobBearer;
    private long cameraCategoryId;
    private long cameraItemId;

    @BeforeEach
    void setUp() throws Exception {
        testSupport.resetDatabase();
        UserAccount staff = testSupport.createUser("Staff Maya", "staff@campus.test", "StaffPass123!", Role.STAFF);
        UserAccount alice = testSupport.createUser("Alice", "alice@campus.test", "StudentPass123!", Role.STUDENT);
        UserAccount bob = testSupport.createUser("Bob", "bob@campus.test", "StudentPass123!", Role.STUDENT);

        staffBearer = testSupport.bearerFor(staff);
        aliceBearer = testSupport.bearerFor(alice);
        bobBearer = testSupport.bearerFor(bob);

        MvcResult catRes = mockMvc.perform(post("/api/categories")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Cameras", "description": "Camera kits" }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        cameraCategoryId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult profileRes = mockMvc.perform(post("/api/profiles")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deskName": "Media Lab",
                                  "email": "media@campus.test",
                                  "equipmentSummary": "Cameras",
                                  "tags": ["media"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long ownerId = objectMapper.readTree(profileRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult itemRes = mockMvc.perform(post("/api/listings")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assetName": "Camera CAM-014",
                                  "assetTag": "CAM-014",
                                  "description": "Mirrorless kit",
                                  "tags": ["camera"],
                                  "ownerId": %d,
                                  "categoryId": %d
                                }
                                """.formatted(ownerId, cameraCategoryId)))
                .andExpect(status().isCreated())
                .andReturn();
        cameraItemId = objectMapper.readTree(itemRes.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void unauthenticatedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/listings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/loans")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void registerCreatesStudentOnlyAndEnforcesRolePermissions() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Carol Student",
                                  "email": "carol@campus.test",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        String carolBearer = "Bearer " + objectMapper.readTree(reg.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(post("/api/categories")
                        .header("Authorization", carolBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Unauthorized Category" }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void endToEndLoanFlowNotificationOwnershipAndDateFiltering() throws Exception {
        LocalDate start = LocalDate.now().plusDays(2);
        LocalDate end = LocalDate.now().plusDays(4);

        // Student filters by category and requested dates
        mockMvc.perform(get("/api/listings")
                        .param("categoryId", String.valueOf(cameraCategoryId))
                        .param("startDate", start.toString())
                        .param("endDate", end.toString())
                        .header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Reject endDate < startDate
        mockMvc.perform(post("/api/loans")
                        .header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemId": %d,
                                  "startDate": "%s",
                                  "endDate": "%s"
                                }
                                """.formatted(cameraItemId, end, start)))
                .andExpect(status().isBadRequest());

        // Alice creates loan request
        MvcResult loanRes = mockMvc.perform(post("/api/loans")
                        .header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemId": %d,
                                  "startDate": "%s",
                                  "endDate": "%s",
                                  "purpose": "Film assignment"
                                }
                                """.formatted(cameraItemId, start, end)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long loanId = objectMapper.readTree(loanRes.getResponse().getContentAsString()).get("id").asLong();

        // Pending request does NOT reserve inventory -> item still available for those dates
        mockMvc.perform(get("/api/listings")
                        .param("categoryId", String.valueOf(cameraCategoryId))
                        .param("startDate", start.toString())
                        .param("endDate", end.toString())
                        .header("Authorization", bobBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Student cannot approve own loan
        mockMvc.perform(post("/api/loans/{id}/approve", loanId)
                        .header("Authorization", aliceBearer))
                .andExpect(status().isForbidden());

        // Staff approves loan
        mockMvc.perform(post("/api/loans/{id}/approve", loanId)
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Ready at Media Lab" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Now overlapping date search excludes the camera, non-overlapping includes it
        mockMvc.perform(get("/api/listings")
                        .param("startDate", end.toString())
                        .param("endDate", end.plusDays(1).toString())
                        .header("Authorization", bobBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/listings")
                        .param("startDate", end.plusDays(1).toString())
                        .param("endDate", end.plusDays(2).toString())
                        .header("Authorization", bobBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Alice sees approval notification and marks it read
        MvcResult notifRes = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("LOAN_APPROVED"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andReturn();
        long notifId = objectMapper.readTree(notifRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        mockMvc.perform(patch("/api/notifications/{id}/read", notifId)
                        .header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // Another student (Bob) cannot read or cancel Alice's loan
        mockMvc.perform(get("/api/loans/{id}", loanId)
                        .header("Authorization", bobBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans/{id}/cancel", loanId)
                        .header("Authorization", bobBearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/loans")
                        .header("Authorization", bobBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Staff records pickup -> CHECKED_OUT
        mockMvc.perform(post("/api/loans/{id}/pickup", loanId)
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.pickedUpAt").isNotEmpty());

        // Student cannot cancel after pickup
        mockMvc.perform(post("/api/loans/{id}/cancel", loanId)
                        .header("Authorization", aliceBearer))
                .andExpect(status().isConflict());

        // Staff records return -> RETURNED
        mockMvc.perform(post("/api/loans/{id}/return", loanId)
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.returnedAt").isNotEmpty());

        // Alice sees completed loan in history
        mockMvc.perform(get("/api/loans")
                        .header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("RETURNED"));
    }

    @Test
    void retiredItemCannotTakeNewLoansAndPickupChecksPreviousReturn() throws Exception {
        LocalDate d1 = LocalDate.now().plusDays(1);
        LocalDate d2 = LocalDate.now().plusDays(2);
        LocalDate d3 = LocalDate.now().plusDays(3);
        LocalDate d4 = LocalDate.now().plusDays(4);

        // Two non-overlapping loans approved
        long loan1 = createLoan(aliceBearer, cameraItemId, d1, d2);
        long loan2 = createLoan(bobBearer, cameraItemId, d3, d4);

        mockMvc.perform(post("/api/loans/{id}/approve", loan1).header("Authorization", staffBearer))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/loans/{id}/approve", loan2).header("Authorization", staffBearer))
                .andExpect(status().isOk());

        // Pick up loan1, do NOT return yet
        mockMvc.perform(post("/api/loans/{id}/pickup", loan1).header("Authorization", staffBearer))
                .andExpect(status().isOk());

        // Picking up loan2 must fail with 409 because item has not been physically returned
        mockMvc.perform(post("/api/loans/{id}/pickup", loan2).header("Authorization", staffBearer))
                .andExpect(status().isConflict());

        // Return loan1 -> now loan2 pickup succeeds
        mockMvc.perform(post("/api/loans/{id}/return", loan1).header("Authorization", staffBearer))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/loans/{id}/pickup", loan2).header("Authorization", staffBearer))
                .andExpect(status().isOk());

        // Retire camera -> new requests rejected with 409
        mockMvc.perform(post("/api/listings/{id}/retire", cameraItemId)
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retired").value(true));

        mockMvc.perform(post("/api/loans")
                        .header("Authorization", aliceBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemId": %d,
                                  "startDate": "%s",
                                  "endDate": "%s"
                                }
                                """.formatted(cameraItemId, d4.plusDays(2), d4.plusDays(3))))
                .andExpect(status().isConflict());
    }

    @Test
    void equipmentImageUploadValidatesMagicBytes() throws Exception {
        MockMultipartFile badFile = new MockMultipartFile(
                "file", "fake.png", "image/png", "not-actually-a-png".getBytes()
        );
        mockMvc.perform(multipart("/api/listings/{id}/image", cameraItemId)
                        .file(badFile)
                        .header("Authorization", staffBearer))
                .andExpect(status().isBadRequest());

        MockMultipartFile validPng = new MockMultipartFile(
                "file", "camera.png", "image/png", VALID_PNG_BYTES
        );
        mockMvc.perform(multipart("/api/listings/{id}/image", cameraItemId)
                        .file(validPng)
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasImage").value(true));

        mockMvc.perform(get("/api/listings/{id}/image", cameraItemId)
                        .header("Authorization", aliceBearer))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
    }

    private long createLoan(String bearer, long itemId, LocalDate start, LocalDate end) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/loans")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemId": %d,
                                  "startDate": "%s",
                                  "endDate": "%s"
                                }
                                """.formatted(itemId, start, end)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }
}
