package com.luyenladau.common.dto.request;

import com.luyenladau.common.enums.ContentStatus;
import jakarta.validation.constraints.*;

public record ContentStatusRequest(@NotNull ContentStatus status, @NotNull @PositiveOrZero Long version) {}
