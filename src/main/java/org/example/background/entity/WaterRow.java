package org.example.background.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class WaterRow {

    private String waterId;
    private Integer stopNumber;
    private String phenotype;
    private String clientAddress;
    private String versionNumber;
    private BigDecimal instantaneousDelivery;
    private String transientFlowSymbol;
    private BigDecimal integratedFlux;
    private BigDecimal integratedFluxDir;
    private BigDecimal integratedFluxInit;
    private BigDecimal cumulativeRunningTime;
    private BigDecimal positiveCumulativeTraffic;
    private BigDecimal positiveCumulativeRunTime;
    private BigDecimal negativeCumulativeTraffic;
    private BigDecimal negativeCumulativeRunningTime;
    private BigDecimal waterTemperature;
    private BigDecimal cellVoltage;
    private BigDecimal caliber;
    private BigDecimal range;
    private String faultCode;
    private String alarmCode;
    private Date acquisitionTime;
    private String diagnosticCode;
    private String isTheDataValid;
    private Date createTime;
    private String r1;
    private String r2;
    private String r3;
    private String damping;
    private String datacheck;
    private String metertype;
    private String waterPlus;
    private String waterCode;
    private String waterAddress;
    private String waterDes;
    private BigDecimal waterRate;

}