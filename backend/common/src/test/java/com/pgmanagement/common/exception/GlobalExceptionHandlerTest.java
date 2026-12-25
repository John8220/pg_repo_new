package com.pgmanagement.common.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new FailingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .setValidator(new LocalValidatorFactoryBean())
            .build();

    @Test
    void businessExceptionMapsToItsStatusAndCode() throws Exception {
        mockMvc.perform(get("/test/bed-taken"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_ALREADY_ALLOCATED"))
                .andExpect(jsonPath("$.type").value(
                        GlobalExceptionHandler.PROBLEM_TYPE_BASE + "bed-already-allocated"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void bodyValidationErrorsListFieldNames() throws Exception {
        mockMvc.perform(post("/test/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasKey("name")));
    }

    @Test
    void malformedBodyIsA400NotA500() throws Exception {
        mockMvc.perform(post("/test/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void duplicateKeyMapsToConflictWithoutLeakingDatabaseDetails() throws Exception {
        mockMvc.perform(get("/test/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"))
                .andExpect(jsonPath("$.detail").value("The resource already exists"));
    }

    @Test
    void unexpectedExceptionsHideInternalDetails() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @RestController
    static class FailingController {

        @GetMapping("/test/bed-taken")
        String bedTaken() {
            throw new BusinessException(ErrorCode.BED_ALREADY_ALLOCATED, "Bed is occupied");
        }

        @GetMapping("/test/duplicate")
        String duplicate() {
            throw new DuplicateKeyException("E11000 duplicate key error collection: attendance_db.attendance");
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("secret internal detail");
        }

        @PostMapping("/test/validated")
        String validated(@Valid @RequestBody Payload payload) {
            return "ok";
        }

        record Payload(@NotBlank String name) {
        }
    }
}
