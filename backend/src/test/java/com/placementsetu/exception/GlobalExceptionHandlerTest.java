package com.placementsetu.exception;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    static class ValidatedPayload {
        @NotBlank(message = "Email is required")
        public String email;
    }

    @RestController
    static class TestErrorController {
        @GetMapping("/test/runtime")
        public void throwRuntime() {
            throw new RuntimeException("Internal NPE at /var/app/SecretService.java:42");
        }

        @GetMapping("/test/db")
        public void throwDb() {
            throw new QueryTimeoutException("ERROR: SELECT password_hash FROM users WHERE id = 1");
        }

        @GetMapping("/test/integrity")
        public void throwIntegrity() {
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint \"student_profiles_appar_id_key\"");
        }

        @GetMapping("/test/illegal-arg")
        public void throwIllegalArg() {
            throw new IllegalArgumentException("No enum constant com.placementsetu.common.enums.UserRole.HACKER");
        }

        @PostMapping("/test/validate")
        public String validate(@Valid @RequestBody ValidatedPayload payload) {
            return payload.email;
        }

        @GetMapping("/test/bad-request")
        public void throwBadRequest() {
            throw new BadRequestException("Drive registration has already closed.");
        }

        @GetMapping("/test/not-found")
        public void throwNotFound() {
            throw new ResourceNotFoundException("Placement drive not found");
        }

        @GetMapping("/test/unauthorized")
        public void throwUnauthorized() {
            throw new UnauthorizedException("Invalid email or password");
        }

        @GetMapping("/test/bad-creds")
        public void throwBadCreds() {
            throw new BadCredentialsException("Invalid email or password");
        }

        @GetMapping("/test/internal-auth")
        public void throwInternalAuth() {
            throw new InternalAuthenticationServiceException("JDBC connection failed for user postgres");
        }

        @GetMapping("/test/forbidden")
        public void throwForbidden() {
            throw new AccessDeniedException("Access is denied");
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestErrorController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void unexpectedRuntimeException_returnsGeneric500WithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/test/runtime"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("An unexpected error occurred. Please try again later.")))
                .andExpect(content().string(not(containsString("SecretService.java"))))
                .andExpect(content().string(not(containsString("NullPointer"))))
                .andExpect(content().string(not(containsString("/var/app"))));
    }

    @Test
    void databaseException_returnsGeneric500WithoutSqlDetails() throws Exception {
        mockMvc.perform(get("/test/db"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("A database error occurred. Please try again later.")))
                .andExpect(content().string(not(containsString("SELECT"))))
                .andExpect(content().string(not(containsString("password_hash"))));
    }

    @Test
    void dataIntegrityViolation_returnsSafeMapped400() throws Exception {
        mockMvc.perform(get("/test/integrity"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("This APAAR / ABC ID is already registered to another student profile.")))
                .andExpect(content().string(not(containsString("student_profiles_appar_id_key"))));
    }

    @Test
    void illegalArgumentException_returnsGeneric400WithoutClassNames() throws Exception {
        mockMvc.perform(get("/test/illegal-arg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Invalid request parameter.")))
                .andExpect(content().string(not(containsString("com.placementsetu"))));
    }

    @Test
    void malformedJsonPayload_returnsGeneric400WithoutJacksonClassNames() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Invalid request payload format. Please check date, time, and numerical fields.")))
                .andExpect(content().string(not(containsString("JsonParseException"))))
                .andExpect(content().string(not(containsString("com.placementsetu"))));
    }

    @Test
    void validationError_preservesSafeUserFieldErrors() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Email is required")))
                .andExpect(jsonPath("$.errors[0].field", is("email")))
                .andExpect(jsonPath("$.errors[0].message", is("Email is required")));
    }

    @Test
    void businessAndAuthExceptions_preserveExpectedStatusesAndSafeMessages() throws Exception {
        mockMvc.perform(get("/test/bad-request"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Drive registration has already closed.")));

        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Placement drive not found")));

        mockMvc.perform(get("/test/unauthorized"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Invalid email or password")));

        mockMvc.perform(get("/test/bad-creds"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Invalid email or password")));

        mockMvc.perform(get("/test/internal-auth"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Authentication failed.")))
                .andExpect(content().string(not(containsString("JDBC"))));

        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("You do not have permission to perform this action")));
    }

    @Test
    void accessDeniedAndAuthFailure_neverLogCredentials() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            mockMvc.perform(get("/test/internal-auth")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/test/forbidden")).andExpect(status().isForbidden());

            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .noneMatch(msg -> msg.contains("JDBC") || msg.contains("password") || msg.contains("Bearer"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
