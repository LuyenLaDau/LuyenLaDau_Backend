package com.luyenladau.common.dto.resposne.interview;

import com.luyenladau.domain.interview.enums.MessageSender;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionMessageResponse {
    private Long id;
    private java.util.UUID clientTurnId;
    private String deliveryStatus;
    private String phase;
    private MessageSender sender;
    private String content;
    private Integer turnIndex;
    private Instant createdAt;
}
