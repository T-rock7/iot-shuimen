// DBTypeEnum.java
package org.example.druid;

public enum DBTypeEnum {
    MASTER("master"),
    SLAVE("slave");

    private final String value;

    DBTypeEnum(String value) {
        this.value = value;
    }

    public String getValue() {
        return this.value;
    }
}
