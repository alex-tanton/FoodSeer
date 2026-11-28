package FoodSeer.audit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import FoodSeer.config.SpringSecurityConfig;
import FoodSeer.exception.ResourceNotFoundException;
import FoodSeer.repositories.UserRepository;
import FoodSeer.security.CustomUserDetailsService;
import FoodSeer.security.DriverStatsAccess;
import FoodSeer.security.JwtAuthenticationFilter;
import FoodSeer.security.JwtTokenProvider;
import FoodSeer.service.UserService;
import FoodSeer.service.impl.JwtAccessDeniedHandler;
import FoodSeer.service.impl.JwtAuthenticationEntryPoint;

@WebMvcTest(controllers = AllergenAuditController.class, properties = {
        "app.jwt-secret=Zm9vZHNlZXItdGVzdC1vbmx5LXNpZ25pbmcta2V5LTMyaXRlbXM=",
        "app.jwt-expiration-milliseconds=60000"
})
@Import({SpringSecurityConfig.class, JwtAuthenticationFilter.class, JwtTokenProvider.class,
        CustomUserDetailsService.class, DriverStatsAccess.class,
        JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class})
class AllergenAuditControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private UserRepository users;

    @MockBean
    private UserService userService;

    @MockBean
    private AllergenAuditService service;

    private static AuditDtos.DishAudit hummusNeedingReview() {
        final AuditDtos.Finding finding = new AuditDtos.Finding(7L, 3L, "SESAME", List.of("SESAME"),
                List.of("tahini"), FindingStatus.OPEN, Instant.parse("2026-11-28T18:00:00Z"), null, null, null);
        return new AuditDtos.DishAudit(3L, "HUMMUS WRAP", List.of("GLUTEN"), "chickpeas, tahini, pita",
                Instant.parse("2026-11-28T18:00:00Z"), "staff_sam", AuditDtos.NEEDS_REVIEW,
                List.of(new AllergenHit("SESAME", "SESAME", "tahini", false)), List.of(finding), List.of(),
                List.of(), List.of());
    }

    private static AuditDtos.DishAudit hummusClean() {
        return new AuditDtos.DishAudit(3L, "HUMMUS WRAP", List.of("GLUTEN", "SESAME"), "chickpeas, tahini, pita",
                Instant.parse("2026-11-28T18:00:00Z"), "staff_sam", AuditDtos.CLEAN,
                List.of(new AllergenHit("SESAME", "SESAME", "tahini", false)), List.of(), List.of(), List.of(),
                List.of());
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanListTheMenu() throws Exception {
        when(service.menu()).thenReturn(List.of(new AuditDtos.DishSummary(3L, "HUMMUS WRAP", List.of("GLUTEN"),
                true, AuditDtos.NEEDS_REVIEW, 1, List.of("SESAME"))));

        mvc.perform(get("/api/audit/dishes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].foodId").value(3))
                .andExpect(jsonPath("$[0].foodName").value("HUMMUS WRAP"))
                .andExpect(jsonPath("$[0].status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$[0].missingTags[0]").value("SESAME"));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanOpenOneDish() throws Exception {
        when(service.dish(3L)).thenReturn(hummusNeedingReview());

        mvc.perform(get("/api/audit/dishes/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients").value("chickpeas, tahini, pita"))
                .andExpect(jsonPath("$.openFindings[0].id").value(7))
                .andExpect(jsonPath("$.openFindings[0].evidence[0]").value("tahini"))
                .andExpect(jsonPath("$.hits[0].substance").value("SESAME"))
                .andExpect(jsonPath("$.hits[0].precautionary").value(false));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanSaveIngredientsAndTheirNameIsRecorded() throws Exception {
        when(service.saveIngredients(3L, "chickpeas, tahini, pita", "staff_sam")).thenReturn(hummusNeedingReview());

        mvc.perform(put("/api/audit/dishes/3/ingredients")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ingredients\":\"chickpeas, tahini, pita\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.openFindings[0].tag").value("SESAME"));

        verify(service).saveIngredients(3L, "chickpeas, tahini, pita", "staff_sam");
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void blankIngredientsAreABadRequest() throws Exception {
        when(service.saveIngredients(eq(3L), eq(""), anyString()))
                .thenThrow(new IllegalArgumentException("Enter the dish's ingredients."));

        mvc.perform(put("/api/audit/dishes/3/ingredients")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ingredients\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter the dish's ingredients."));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void unknownDishIsNotFound() throws Exception {
        when(service.dish(99L)).thenThrow(new ResourceNotFoundException("Food does not exist with id 99"));

        mvc.perform(get("/api/audit/dishes/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanAuditOneDishAgain() throws Exception {
        when(service.audit(3L)).thenReturn(hummusNeedingReview());

        mvc.perform(post("/api/audit/dishes/3/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.foodId").value(3));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void auditingADishWithoutIngredientsIsAConflict() throws Exception {
        when(service.audit(4L)).thenThrow(new IllegalStateException("Add the dish's ingredients before auditing it."));

        mvc.perform(post("/api/audit/dishes/4/audit"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Add the dish's ingredients before auditing it."));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanAuditTheWholeMenu() throws Exception {
        when(service.auditMenu()).thenReturn(new AuditDtos.MenuAuditResult(8, 5, 10, 2));

        mvc.perform(post("/api/audit/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dishesAudited").value(8))
                .andExpect(jsonPath("$.dishesNeedingReview").value(5))
                .andExpect(jsonPath("$.openFindings").value(10))
                .andExpect(jsonPath("$.newFindings").value(2));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanApplyAFix() throws Exception {
        when(service.applyFix(7L, "staff_sam")).thenReturn(hummusClean());

        mvc.perform(post("/api/audit/findings/7/fix"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLEAN"))
                .andExpect(jsonPath("$.tags[1]").value("SESAME"));

        verify(service).applyFix(7L, "staff_sam");
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void fixingAFindingThatIsNotOpenIsAConflict() throws Exception {
        when(service.applyFix(7L, "staff_sam")).thenThrow(new IllegalStateException("This finding is already fixed."));

        mvc.perform(post("/api/audit/findings/7/fix"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This finding is already fixed."));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanDismissWithAReason() throws Exception {
        when(service.dismiss(7L, "We use tamari, which is wheat free", "staff_sam")).thenReturn(hummusClean());

        mvc.perform(post("/api/audit/findings/7/dismiss")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"We use tamari, which is wheat free\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLEAN"));

        verify(service).dismiss(7L, "We use tamari, which is wheat free", "staff_sam");
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void dismissingWithoutAReasonIsABadRequest() throws Exception {
        when(service.dismiss(eq(7L), eq(" "), anyString()))
                .thenThrow(new IllegalArgumentException("Give a reason for dismissing this finding."));

        mvc.perform(post("/api/audit/findings/7/dismiss")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Give a reason for dismissing this finding."));
    }

    @Test
    @WithMockUser(username = "staff_sam", roles = "STAFF")
    void staffCanReadTheSummary() throws Exception {
        when(service.summary()).thenReturn(new AuditDtos.Summary(30, 8, 3, 5, 10, 2, 1));

        mvc.perform(get("/api/audit/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dishes").value(30))
                .andExpect(jsonPath("$.withIngredients").value(8))
                .andExpect(jsonPath("$.needsReview").value(5))
                .andExpect(jsonPath("$.openFindings").value(10))
                .andExpect(jsonPath("$.fixed").value(2))
                .andExpect(jsonPath("$.dismissed").value(1));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminsCanUseTheAuditorToo() throws Exception {
        when(service.menu()).thenReturn(List.of());

        mvc.perform(get("/api/audit/dishes"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "cara", roles = "CUSTOMER")
    void customersAreForbidden() throws Exception {
        mvc.perform(get("/api/audit/dishes")).andExpect(status().isForbidden());
        mvc.perform(post("/api/audit/run")).andExpect(status().isForbidden());
        mvc.perform(post("/api/audit/findings/7/fix")).andExpect(status().isForbidden());

        verify(service, never()).auditMenu();
        verify(service, never()).applyFix(anyLong(), anyString());
    }

    @Test
    @WithMockUser(username = "dan", roles = "DRIVER")
    void driversAreForbidden() throws Exception {
        mvc.perform(put("/api/audit/dishes/3/ingredients")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ingredients\":\"tahini\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).saveIngredients(any(), any(), any());
    }

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/audit/dishes")).andExpect(status().isUnauthorized());
        verify(service, never()).menu();
    }
}
