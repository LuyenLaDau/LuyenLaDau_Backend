package com.luyenladau.domain.questionbank.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Keeps initialization recorded after an admin deletes all questions. */
@Entity
@Table(name = "question_bank_seed_state")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class QuestionBankSeedState {
    @Id
    private String id;
}
