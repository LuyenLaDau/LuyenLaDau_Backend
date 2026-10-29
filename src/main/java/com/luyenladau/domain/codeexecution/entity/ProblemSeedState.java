package com.luyenladau.domain.codeexecution.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

/** Records initialization even if an admin later deletes every problem. */
@Entity
@Table(name = "problem_seed_state")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProblemSeedState {
    @Id
    private String id;
}
