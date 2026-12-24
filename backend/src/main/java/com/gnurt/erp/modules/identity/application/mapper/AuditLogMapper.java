package com.gnurt.erp.modules.identity.application.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.identity.api.dto.AuditLogDtos.AuditLogResponse;
import com.gnurt.erp.modules.identity.domain.AuditLog;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

@Mapper(componentModel = "spring")
public abstract class AuditLogMapper {

    @Autowired
    protected ObjectMapper objectMapper;

    @Mapping(target = "beforeJson", expression = "java(writeJson(log.getBeforeJson()))")
    @Mapping(target = "afterJson", expression = "java(writeJson(log.getAfterJson()))")
    public abstract AuditLogResponse toResponse(AuditLog log);

    protected String writeJson(Map<String, Object> value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }
}
