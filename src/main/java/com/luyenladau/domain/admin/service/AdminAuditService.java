package com.luyenladau.domain.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.domain.admin.entity.AdminAuditEvent;
import com.luyenladau.domain.admin.repository.AdminAuditRepository;
import com.luyenladau.domain.auth.service.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.Map;

@Service @RequiredArgsConstructor
public class AdminAuditService {
    private final AdminAuditRepository events;
    private final CurrentUserService currentUser;
    private final ObjectMapper json;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String type, Object id, Map<String, ?> before, Map<String, ?> after) {
        try {
            events.save(AdminAuditEvent.builder().actorId(currentUser.requireId()).action(action).targetType(type).targetId(id.toString())
                    .beforeState(json.writeValueAsString(before)).afterState(json.writeValueAsString(after)).build());
        } catch (JsonProcessingException invalid) { throw new IllegalStateException("Cannot record administrative change", invalid); }
    }
}
