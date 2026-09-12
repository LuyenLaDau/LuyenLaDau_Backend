package com.luyenladau.common.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum PersonaEnum {
    STRICT_TECH_LEAD("strict_tech_lead"),
    FRIENDLY_HR("friendly_hr"),
    BEHAVIORAL_HR("behavioral_hr"),
    SENIOR_ENGINEER("senior_engineer"),
    SYSTEM_DESIGN_ENGINEER("system_design_engineer"),
    PRODUCT_MANAGER("product_manager");

    private final String value;

    PersonaEnum(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static PersonaEnum fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (PersonaEnum persona : PersonaEnum.values()) {
            if (persona.value.equalsIgnoreCase(value) || persona.name().equalsIgnoreCase(value)) {
                return persona;
            }
        }
        // Fallback or default
        return STRICT_TECH_LEAD;
    }
}
