package com.ridemitra.backend.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestExceptionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.TestExceptionController.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsBadRequestWithFieldErrorsWhenValidationFails() throws Exception {
        mockMvc.perform(post("/api/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/validate"))
                .andExpect(jsonPath("$.fieldErrors.name").value("Name must not be blank."));
    }

    @Test
    void returnsBadRequestForMalformedJsonBody() throws Exception {
        mockMvc.perform(post("/api/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/validate"));
    }

    @Test
    void returnsBadRequestForInvalidRequestException() throws Exception {
        mockMvc.perform(get("/api/test-errors/invalid-request"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Pickup time cannot be in the past."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/invalid-request"));
    }

    @Test
    void returnsNotFoundForResourceNotFoundException() throws Exception {
        mockMvc.perform(get("/api/test-errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Requested item was not found."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/not-found"));
    }

    @Test
    void returnsNotFoundForUnmappedEndpoint() throws Exception {
        mockMvc.perform(get("/api/test-errors/non-existent-route"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Requested resource was not found."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/non-existent-route"));
    }

    @Test
    void returnsSanitizedInternalServerErrorWithoutLeakingInternalDetails() throws Exception {
        mockMvc.perform(get("/api/test-errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("An unexpected internal server error occurred."))
                .andExpect(jsonPath("$.path").value("/api/test-errors/unexpected"))
                .andExpect(content().string(not(containsString("secret_db_password"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    record SamplePayload(
            @NotBlank(message = "Name must not be blank.")
            String name
    ) {
    }

    @RestController
    @RequestMapping("/api/test-errors")
    static class TestExceptionController {

        @PostMapping("/validate")
        String validate(@Valid @RequestBody SamplePayload payload) {
            return payload.name();
        }

        @GetMapping("/invalid-request")
        void invalidRequest() {
            throw new InvalidRequestException("Pickup time cannot be in the past.");
        }

        @GetMapping("/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Requested item was not found.");
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("Internal failure with secret_db_password leaked");
        }
    }
}
