package edu.sst.campusequipmentlending;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.sst.campusequipmentlending.entity.Role;
import edu.sst.campusequipmentlending.entity.UserAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CampusEquipmentLendingLab02IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestSupport testSupport;

    private String staffBearer;

    @BeforeEach
    void setUp() {
        testSupport.resetDatabase();
        UserAccount staff = testSupport.createUser("Staff One", "staff@campus.test", "StaffPass123!", Role.STAFF);
        staffBearer = testSupport.bearerFor(staff);
    }

    @Test
    void fullLab02CrudSearchAndErrorContract() throws Exception {
        // 1. Create Media Lab Lending Desk (201)
        String profilePayload = """
                {
                  "deskName": "Media Lab Lending Desk",
                  "email": "media-desk@example.test",
                  "equipmentSummary": "Camera and audio equipment",
                  "tags": ["Media", "media"]
                }
                """;
        MvcResult createProfileRes = mockMvc.perform(post("/api/profiles")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profilePayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deskName").value("Media Lab Lending Desk"))
                .andExpect(jsonPath("$.email").value("media-desk@example.test"))
                .andExpect(jsonPath("$.tags", hasSize(1)))
                .andExpect(jsonPath("$.tags", hasItem("media")))
                .andReturn();

        JsonNode createdProfile = objectMapper.readTree(createProfileRes.getResponse().getContentAsString());
        long profileId = createdProfile.get("id").asLong();

        // 2. Duplicate contact email ignore-case -> 409
        mockMvc.perform(post("/api/profiles")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profilePayload.replace("media-desk@example.test", "MEDIA-DESK@example.test")))
                .andExpect(status().isConflict());

        // 3. Create Camera CAM-014 under that profile (201)
        String itemPayload = """
                {
                  "assetName": "Camera CAM-014",
                  "description": "Mirrorless camera kit with battery and bag",
                  "tags": ["Camera"],
                  "ownerId": %d
                }
                """.formatted(profileId);
        MvcResult createItemRes = mockMvc.perform(post("/api/listings")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetName").value("Camera CAM-014"))
                .andExpect(jsonPath("$.ownerId").value(profileId))
                .andExpect(jsonPath("$.tags", hasItem("camera")))
                .andReturn();

        long itemId = objectMapper.readTree(createItemRes.getResponse().getContentAsString()).get("id").asLong();

        // 4. Mixed-case tag search returns distinct record once; no match returns []
        mockMvc.perform(get("/api/profiles/search").param("tag", "MeDiA")
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(profileId));

        mockMvc.perform(get("/api/listings/search").param("tag", "CAMERA")
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(itemId));

        mockMvc.perform(get("/api/listings/search").param("tag", "nonexistent")
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // 5. Retrieve listings by owner (existing -> list, unknown -> 404)
        mockMvc.perform(get("/api/listings/by-owner/{ownerId}", profileId)
                        .header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(itemId));

        mockMvc.perform(get("/api/listings/by-owner/{ownerId}", 99999L)
                        .header("Authorization", staffBearer))
                .andExpect(status().isNotFound());

        // 6. PUT replaces full editable state while preserving ID
        String replaceProfilePayload = """
                {
                  "deskName": "Media Lab Desk B",
                  "email": "media-desk@example.test",
                  "equipmentSummary": "Cameras, lenses, and microphones",
                  "tags": ["media", "audio"]
                }
                """;
        mockMvc.perform(put("/api/profiles/{id}", profileId)
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(replaceProfilePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(profileId))
                .andExpect(jsonPath("$.deskName").value("Media Lab Desk B"))
                .andExpect(jsonPath("$.tags", hasSize(2)));

        // 7. PATCH updates only supplied field; explicit null preserves existing values
        String patchProfilePayload = """
                {
                  "deskName": null,
                  "equipmentSummary": "Updated summary only"
                }
                """;
        mockMvc.perform(patch("/api/profiles/{id}", profileId)
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patchProfilePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deskName").value("Media Lab Desk B"))
                .andExpect(jsonPath("$.email").value("media-desk@example.test"))
                .andExpect(jsonPath("$.equipmentSummary").value("Updated summary only"));

        // 8. PATCH with blank required string -> 400
        mockMvc.perform(patch("/api/profiles/{id}", profileId)
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "deskName": "   " }
                                """))
                .andExpect(status().isBadRequest());

        // 9. Blank tag search -> 400, missing record -> 404, invalid owner -> 404
        mockMvc.perform(get("/api/profiles/search").param("tag", "  ")
                        .header("Authorization", staffBearer))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/listings/{id}", 99999L)
                        .header("Authorization", staffBearer))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/listings")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "assetName": "Orphan Item",
                                  "ownerId": 99999
                                }
                                """))
                .andExpect(status().isNotFound());

        // 10. Invalid email -> 400
        mockMvc.perform(post("/api/profiles")
                        .header("Authorization", staffBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deskName": "Bad Desk",
                                  "email": "not-an-email"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}
