package edu.sst.campusequipmentlending;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.sst.campusequipmentlending.entity.Role;
import edu.sst.campusequipmentlending.entity.UserAccount;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConcurrentLoanApprovalIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestSupport testSupport;

    private String staff1Bearer;
    private String staff2Bearer;
    private String aliceBearer;
    private String bobBearer;
    private long cameraId;

    @BeforeEach
    void setUp() throws Exception {
        testSupport.resetDatabase();
        UserAccount staff1 = testSupport.createUser("Staff One", "staff1@campus.test", "StaffPass123!", Role.STAFF);
        UserAccount staff2 = testSupport.createUser("Staff Two", "staff2@campus.test", "StaffPass123!", Role.STAFF);
        UserAccount alice = testSupport.createUser("Alice", "alice@campus.test", "StudentPass123!", Role.STUDENT);
        UserAccount bob = testSupport.createUser("Bob", "bob@campus.test", "StudentPass123!", Role.STUDENT);

        staff1Bearer = testSupport.bearerFor(staff1);
        staff2Bearer = testSupport.bearerFor(staff2);
        aliceBearer = testSupport.bearerFor(alice);
        bobBearer = testSupport.bearerFor(bob);

        MvcResult profileRes = mockMvc.perform(post("/api/profiles")
                        .header("Authorization", staff1Bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deskName": "Media Lab",
                                  "email": "media@campus.test",
                                  "tags": ["media"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long ownerId = objectMapper.readTree(profileRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult itemRes = mockMvc.perform(post("/api/listings")
                        .header("Authorization", staff1Bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assetName": "Camera CAM-014",
                                  "assetTag": "CAM-014",
                                  "ownerId": %d,
                                  "tags": ["camera"]
                                }
                                """.formatted(ownerId)))
                .andExpect(status().isCreated())
                .andReturn();
        cameraId = objectMapper.readTree(itemRes.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void twoStaffApprovingOverlappingLoansSimultaneouslyAllowsExactlyOne() throws Exception {
        LocalDate start = LocalDate.now().plusDays(5);
        LocalDate end = LocalDate.now().plusDays(8);

        long aliceLoanId = submitLoan(aliceBearer, start, end);
        long bobLoanId = submitLoan(bobBearer, start.plusDays(1), end.plusDays(1));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/loans/{id}/approve", aliceLoanId)
                                .header("Authorization", staff1Bearer))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/loans/{id}/approve", bobLoanId)
                                .header("Authorization", staff2Bearer))
                        .andReturn().getResponse().getStatus();
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();

            List<Integer> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            // Identify winner and verify the other student cannot read or cancel it
            long winningLoanId = statuses.get(0) == 200 ? aliceLoanId : bobLoanId;
            String otherStudentBearer = winningLoanId == aliceLoanId ? bobBearer : aliceBearer;

            mockMvc.perform(get("/api/loans/{id}", winningLoanId)
                            .header("Authorization", otherStudentBearer))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/loans/{id}/cancel", winningLoanId)
                            .header("Authorization", otherStudentBearer))
                    .andExpect(status().isForbidden());
        } finally {
            pool.shutdownNow();
        }
    }

    private long submitLoan(String bearer, LocalDate start, LocalDate end) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/loans")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemId": %d,
                                  "startDate": "%s",
                                  "endDate": "%s"
                                }
                                """.formatted(cameraId, start, end)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }
}
