// WaterMonthRow.java
package org.example.background.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class WaterMonthRow {
    private String waterMonthId;
    private String clientAddress;
    private BigDecimal integratedFlux; // 累计
    private BigDecimal amountWater;    // 水量（Δ）
    private BigDecimal waterRate;      // 可空
    private BigDecimal price;          // 可空
    private Date acquisitionTime;      // 当月 1 日 00:00:00
    private Date createTime;
    private String remark1;
    private String remark2;
    private String remark3;
    private String remark4;
    private String remark5;
}
