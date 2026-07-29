package com.luyenladau.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

public enum PersonaEnum {
    STRICT_TECH_LEAD("strict_tech_lead"),
    FRIENDLY_HR("friendly_hr"),
    SENIOR_ENGINEER("senior_engineer"),
    PRODUCT_MANAGER("product_manager");

    private final String value;

    PersonaEnum(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }
}
