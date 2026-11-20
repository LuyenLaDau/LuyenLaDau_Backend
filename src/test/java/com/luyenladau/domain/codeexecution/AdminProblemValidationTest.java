package com.luyenladau.domain.codeexecution;

import com.luyenladau.common.dto.request.codeexecution.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class AdminProblemValidationTest {
    private CreateProblemRequest validRequest() {
        return CreateProblemRequest.builder().code("#999").title("Empty output").difficulty("EASY")
                .category("Array").description("Do not print anything.").timeLimitSeconds(60)
                .languages(Map.of("python", CreateProblemRequest.LanguageItem.builder()
                        .label("Python").filename("solution.py").monacoLanguage("python").code("pass").build()))
                .testCases(List.of(CreateProblemRequest.TestCaseItem.builder().input("").expectedOutput("").build()))
                .build();
    }

    @Test void acceptsAValidProblemWithEmptyStdout() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(validRequest())).isEmpty();
        }
    }

    @Test void creationNeedsNoManualCodeAndJsonCannotOverrideGeneratedMetadata() throws Exception {
        var request = validRequest();
        request.setCode(null);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(request)).isEmpty();
        }
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var decoded = mapper.readValue("{\"code\":\"chosen\",\"acceptedRate\":\"100%\",\"timeLimitDisplay\":\"9 days\"}", UpdateProblemRequest.class);
        assertThat(decoded.getCode()).isNull();
        assertThat(decoded.getAcceptedRate()).isNull();
        assertThat(decoded.getTimeLimitDisplay()).isNull();
    }

    @Test void rejectsMissingLanguagesAndTests() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = validRequest();
            request.setLanguages(Map.of());
            request.setTestCases(List.of());
            assertThat(factory.getValidator().validate(request)).hasSize(2);
            request.setLanguages(null);
            request.setTestCases(null);
            assertThat(factory.getValidator().validate(request)).hasSize(2);
        }
    }

    @Test void validatesLanguageKeysAndNestedBoilerplateFields() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = validRequest();
            request.setLanguages(Map.of("rust", request.getLanguages().get("python")));
            assertThat(factory.getValidator().validate(request)).isNotEmpty();
            request.setLanguages(Map.of("python", CreateProblemRequest.LanguageItem.builder().build()));
            assertThat(factory.getValidator().validate(request)).hasSize(4);
        }
    }

    @Test void allowsOmittedUpdateFieldsButRejectsBlankRequiredFieldsAndEmptyCollections() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(UpdateProblemRequest.builder().build())).isEmpty();
            var request = UpdateProblemRequest.builder().code(" ").title("").category("\t")
                    .description("\n").languages(Map.of()).testCases(List.of()).build();
            assertThat(factory.getValidator().validate(request)).hasSize(5);
        }
    }

    @Test void rejectsNullNestedTestAndNullExpectedOutput() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = validRequest();
            request.setTestCases(Arrays.asList((CreateProblemRequest.TestCaseItem) null));
            assertThat(factory.getValidator().validate(request)).isNotEmpty();
            request.setTestCases(List.of(CreateProblemRequest.TestCaseItem.builder().build()));
            assertThat(factory.getValidator().validate(request)).isNotEmpty();
        }
    }
}
