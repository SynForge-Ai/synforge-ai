package ai.synforge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.synforge.common.ApiError.Code;
import ai.synforge.common.ApiError.Detail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(ErrorHandlerTest.ProbeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ErrorHandlerTest.ProbeController.class, ErrorHandler.class})
class ErrorHandlerTest {

    @Autowired
    MockMvc mockMvc;

    @RestController
    static class ProbeController {
        record Input(@NotBlank String name) {}

        @GetMapping("/api/v1/probe/api-error")
        void apiError() {
            throw ApiError.exception(
                    Code.CONTRACT_NOT_APPROVED,
                    "Approve the Work Contract before starting.",
                    List.of(new Detail("contractId", "status is draft")));
        }

        @PostMapping("/api/v1/probe/validate")
        void validate(@Valid @RequestBody Input input) {}

        @GetMapping("/api/v1/probe/boom")
        void boom() {
            throw new RuntimeException("db password=secret leaked");
        }
    }

    @Test
    void apiExceptionMatchesSection144Shape() throws Exception {
        mockMvc.perform(get("/api/v1/probe/api-error"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("CONTRACT_NOT_APPROVED"))
                .andExpect(jsonPath("$.error.message").value("Approve the Work Contract before starting."))
                .andExpect(jsonPath("$.error.details[0].field").value("contractId"))
                .andExpect(jsonPath("$.error.details[0].issue").value("status is draft"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }

    @Test
    void validationErrorReturns400WithFieldDetails() throws Exception {
        mockMvc.perform(post("/api/v1/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("name"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }

    @Test
    void unexpectedExceptionHidesInternalMessage() throws Exception {
        mockMvc.perform(get("/api/v1/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value("An unexpected internal error occurred."))
                .andExpect(jsonPath("$.error.details").isArray())
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }

    @Test
    void idsAndPagingHelpersWork() {
        UUID id = Ids.newId();
        assertThat(id.version()).isEqualTo(7);
        assertThat(Ids.parseUuid(id.toString(), "id")).isEqualTo(id);
        assertThatThrownBy(() -> Ids.parseUuid("not-a-uuid", "id"))
                .isInstanceOf(ApiError.ApiException.class);

        assertThat(Paging.clampLimit(null)).isEqualTo(50);
        assertThat(Paging.clampLimit(25)).isEqualTo(25);
        assertThatThrownBy(() -> Paging.clampLimit(101))
                .isInstanceOf(ApiError.ApiException.class);

        String cursor = Paging.encodeCursor(id);
        assertThat(Paging.decodeCursor(cursor)).isEqualTo(id);
    }
}
