package com.winston.ailegaladvisor.modules.knowledge.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 法律文献分类。
 */
public enum LawCategory {

    LABOR("劳动人事"),
    CONSUMER("消费维权"),
    RENTAL("房屋租赁"),
    CONTRACT("合同债务"),
    CIVIL("民商事一般"),
    PROCEDURE("诉讼程序"),
    OTHER("其他");

    private final String label;

    LawCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String getCode() {
        return name();
    }

    public static Optional<LawCategory> fromCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(c -> c.name().equalsIgnoreCase(code.trim()))
                .findFirst();
    }
}
