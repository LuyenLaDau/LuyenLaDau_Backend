package com.luyenladau.domain.questionbank;

import com.luyenladau.common.dto.request.questionbank.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class QuestionBankValidationTest {
    @Test void omittedFieldsAndExplicitlyClearedOptionalFieldsAreValidUpdates() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(UpdateQuestionBankRequest.builder().build())).isEmpty();
            assertThat(factory.getValidator().validate(UpdateQuestionBankRequest.builder()
                    .domain("").targetRoles(List.of()).skills(List.of()).build())).isEmpty();
        }
    }

    @Test void requiredFieldsCannotBeReplacedWithWhitespace() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(UpdateQuestionBankRequest.builder()
                    .category(" ").level("\t").question("\n").answer("").build())).hasSize(4);
        }
    }

    @Test void metadataLengthsAndTagElementsAreValidated() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(UpdateQuestionBankRequest.builder()
                    .category("x".repeat(101)).domain("x".repeat(101)).level("x".repeat(31))
                    .targetRoles(Arrays.asList((String) null)).skills(List.of(" ")).build())).hasSize(5);
        }
    }
}
