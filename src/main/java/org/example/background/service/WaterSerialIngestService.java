package org.example.background.service;

import org.example.background.dao.WaterRowDao;
import org.example.background.entity.WaterDayRow;
import org.example.background.entity.WaterMonthRow;
import org.example.background.entity.WaterRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

@Service
public class WaterSerialIngestService {

    private static final Logger log = LoggerFactory.getLogger(WaterSerialIngestService.class);

    @Resource
    private WaterRowDao waterRowDao;

    // 业务常量（按现场改）
    private static final String PHENOTYPE = "水门水表";

    /** 为防止一次性补太多小时，可设上限（例如 72 小时） */
    private static final int MAX_BACKFILL_HOURS = 72;

    /**
     * 保存 MQTT 的流水数据（支持多通道、带设备时间戳）。
     *
     * @param deviceCode  设备编号
     * @param totalM3     累计读数（m³）
     * @param deltaM3     本次增量（目前等于 total，可按需要调整）
     * @param battery     电池电量（百分比，-1 表示未知）
     * @param rawHex      原始 HEX 报文
     * @param clientAddr  来源地址（这里传 topic 即可）
     * @param channel     通道号（0/1/2...）
     * @param sampleTime  设备上报的时间（已经按北京时间换算），用于采集时间取整点
     */
    public void saveFromSerial(String deviceCode,
                               double totalM3,
                               double deltaM3,
                               int battery,
                               String rawHex,
                               String clientAddr,
                               Integer channel,
                               Date sampleTime) {

        if (channel == null) channel = 0;
        String source = "mqtt";

        // 如果没解析到设备时间戳，兜底用本地当前时间
        Date baseTime = (sampleTime != null) ? sampleTime : new Date();
        // 按小时取整，例如 16:23 → 16:00
        Date nowHour = truncateToHour(baseTime);

        // 先补录缺失小时（基于历史记录 + 当前累计值）
        try {
            backfillMissingHours(deviceCode, totalM3, clientAddr, channel, nowHour);
        } catch (Exception e) {
            log.error("补录缺失小时失败 device={}, err={}", deviceCode, e.getMessage(), e);
        }

        // 查当前小时是否已有记录（按设备 + 整点时间）
        WaterRow probeCur = new WaterRow();
        probeCur.setWaterCode(deviceCode);
        probeCur.setAcquisitionTime(nowHour);
        WaterRow existsCur = waterRowDao.selectByCodeAndTime(probeCur);

        // 查本月最新一条，用于计算增量
        WaterRow last = selectLastByCodeSameMonth(deviceCode);
        double prevTotal = (last != null && last.getIntegratedFlux() != null)
                ? last.getIntegratedFlux().doubleValue() : -1.0;

        // 累计差值（保留四位小数，避免 0.0072 被四舍五入成 0.01）
        BigDecimal effDelta = bd(Math.max(0.0,
                (prevTotal < 0 ? deltaM3 : (totalM3 - prevTotal))), 4);
        BigDecimal totalBD = bd(totalM3, 4);

        WaterRow row = new WaterRow();
        if (existsCur != null && existsCur.getWaterId() != null) {
            row.setWaterId(existsCur.getWaterId());
        } else {
            row.setWaterId(md5(deviceCode + "|" + fmtHour(nowHour)));
        }

        // ===== 基本字段 =====
        row.setStopNumber(channel);     // ✔ 通道号写入 stop_number
        row.setPhenotype(PHENOTYPE);
        row.setClientAddress(deviceCode);
        row.setVersionNumber(source);   // ✔ 标记来源：mqtt

        row.setIntegratedFlux(totalBD);        // 累计
        row.setInstantaneousDelivery(effDelta);// 本小时增量
        row.setTransientFlowSymbol(effDelta.signum() >= 0 ? "正向" : "反向");
        row.setIntegratedFluxDir(effDelta);    // 实际使用量 = 增量

        row.setIntegratedFluxInit(null);
        row.setCumulativeRunningTime(null);
        row.setPositiveCumulativeTraffic(totalBD);
        row.setPositiveCumulativeRunTime(null);
        row.setNegativeCumulativeTraffic(BigDecimal.ZERO);
        row.setNegativeCumulativeRunningTime(null);
        row.setWaterTemperature(null);
        row.setCellVoltage(null);
        row.setCaliber(null);
        row.setRange(null);
        row.setFaultCode("正常");
        row.setAlarmCode("正常");
        row.setDiagnosticCode(null);
        row.setIsTheDataValid("有效");

        row.setAcquisitionTime(nowHour);       // ✔ 用设备时间整点
        row.setCreateTime(new Date());

        row.setR1(truncateByGbk(rawHex, 490));
        row.setR2(null);
        row.setR3("source=mqtt|mode=hourly");

        row.setDamping(null);
        row.setDatacheck("1");
        row.setMetertype(null);
        row.setWaterPlus(null);

        row.setWaterCode(deviceCode);
        row.setWaterAddress(clientAddr);

        boolean ok;
        if (existsCur == null) {
            ok = waterRowDao.insert(row) > 0;
            log.info("水门入库【新增】success={}, device={}, channel={}, hour={}, total={}, delta={}",
                    ok, deviceCode, channel, fmtHour(nowHour), totalBD, effDelta);
        } else {
            ok = waterRowDao.updateByPrimaryKey(row) > 0;
            log.info("水门入库【更新】success={}, device={}, channel={}, hour={}, total={}, delta={}",
                    ok, deviceCode, channel, fmtHour(nowHour), totalBD, effDelta);
        }

        if (ok) {
            // 更新设备表的更新时间 + 电池电量
            try {
                waterRowDao.updateDeviceTime(row.getClientAddress(), battery);
            } catch (Exception e) {
                log.error("更新设备表失败：{}", e.getMessage());
            }

            // 若命中 00:00:00 → 写天/月聚合
            try {
                if (isMidnight(nowHour)) {
                    maybeUpsertDayAndMonth(deviceCode, nowHour, totalBD);
                }
            } catch (Exception e) {
                log.error("零点聚合失败：{}", e.getMessage());
            }
        }
    }

    /**
     * 补录从“lastHour+1”到“nowHour-1”的每个缺失整点；若某个补录小时是 00:00:00，同步写天/月聚合。
     */
    private void backfillMissingHours(String deviceCode,
                                      double currentTotal,
                                      String clientAddr,
                                      Integer channel,
                                      Date nowHour) {
        WaterRow last = selectLastByCodeSameMonth(deviceCode);
        if (last == null || last.getAcquisitionTime() == null || last.getIntegratedFlux() == null) {
            return;
        }

        Date prevHour = truncateToHour(last.getAcquisitionTime());
        int diffHours = hoursBetween(prevHour, nowHour);
        if (diffHours <= 1) return;

        if (diffHours > MAX_BACKFILL_HOURS) {
            log.warn("补录跨度过大：device={}, diffHours={} (>max={})，仅补到上限。", deviceCode, diffHours, MAX_BACKFILL_HOURS);
            diffHours = MAX_BACKFILL_HOURS;
        }

        double prevTotal = last.getIntegratedFlux().doubleValue();
        double deltaTotal = currentTotal - prevTotal;
        if (deltaTotal < 0) deltaTotal = 0;

        long deltaCents = Math.round(deltaTotal * 10000.0); // 四位小数
        long perHourCents = deltaCents / diffHours;
        // 余数留给“当前小时”，不分配到补录小时

        for (int h = 1; h <= diffHours - 1; h++) {
            Date fillHour = addHours(prevHour, h);

            WaterRow probe = new WaterRow();
            probe.setWaterCode(deviceCode);
            probe.setAcquisitionTime(fillHour);
            WaterRow exists = waterRowDao.selectByCodeAndTime(probe);
            if (exists != null) continue;

            double fillTotal = (prevTotal * 10000.0 + perHourCents * h) / 10000.0;
            BigDecimal fillTotalBD = bd(fillTotal, 4);
            BigDecimal hourDeltaBD = bd(perHourCents / 10000.0, 4);

            WaterRow row = new WaterRow();
            row.setWaterId(md5(deviceCode + "|" + fmtHour(fillHour)));

            row.setStopNumber(channel);
            row.setPhenotype(PHENOTYPE);
            row.setClientAddress(deviceCode);
            row.setVersionNumber("backfill");

            row.setIntegratedFlux(fillTotalBD);
            row.setInstantaneousDelivery(hourDeltaBD);
            row.setTransientFlowSymbol("正向");
            row.setIntegratedFluxDir(hourDeltaBD);

            row.setIntegratedFluxInit(null);
            row.setCumulativeRunningTime(null);
            row.setPositiveCumulativeTraffic(fillTotalBD);
            row.setPositiveCumulativeRunTime(null);
            row.setNegativeCumulativeTraffic(BigDecimal.ZERO);
            row.setNegativeCumulativeRunningTime(null);
            row.setWaterTemperature(null);
            row.setCellVoltage(null);
            row.setCaliber(null);
            row.setRange(null);
            row.setFaultCode("正常");
            row.setAlarmCode("正常");
            row.setDiagnosticCode(null);
            row.setIsTheDataValid("有效");

            row.setAcquisitionTime(fillHour);
            row.setCreateTime(new Date());

            String backfillInfo = "BACKFILL:prev=" + fmtHour(prevHour)
                    + ",curr=" + fmtHour(nowHour)
                    + ",perHour=" + hourDeltaBD;
            row.setR1(truncateByGbk(backfillInfo, 490));
            row.setR2(null);
            row.setR3("source=backfill|mode=hourly");

            row.setDamping(null);
            row.setDatacheck("1");
            row.setMetertype(null);
            row.setWaterPlus(null);

            row.setWaterCode(deviceCode);
            row.setWaterAddress(clientAddr);
            row.setWaterDes(null);
            row.setWaterRate(null);

            boolean ok = waterRowDao.insert(row) > 0;
            log.info("水门-补录 缺失小时 success={}, device={}, hour={}, total={}, delta={}",
                    ok, deviceCode, fmtHour(fillHour), fillTotalBD, hourDeltaBD);

            if (ok && isMidnight(fillHour)) {
                try {
                    maybeUpsertDayAndMonth(deviceCode, fillHour, fillTotalBD);
                } catch (Exception e) {
                    log.error("补录零点聚合失败：device={}, hour={}, err={}", deviceCode, fmtHour(fillHour), e.getMessage(), e);
                }
            }
        }
    }

    /** 命中 00:00:00 → 天表；若 day=1 再写月表。Δ=当期累计-上期累计（负值置空）。 */
    private void maybeUpsertDayAndMonth(String deviceCode, Date hour, BigDecimal integratedTotal) {
        if (!isMidnight(hour)) return;

        // ===== 天表 =====
        Date dayZero = truncateToDay(hour);
        Date prevDayZero = addDays(dayZero, -1);

        WaterDayRow prevDay = waterRowDao.selectDayByAddrAndTime(deviceCode, prevDayZero);

        BigDecimal dayAmount = null;
        if (integratedTotal != null && prevDay != null && prevDay.getIntegratedFlux() != null) {
            dayAmount = integratedTotal.subtract(prevDay.getIntegratedFlux()).setScale(2, RoundingMode.HALF_UP);
            if (dayAmount.signum() < 0) dayAmount = null;
        }

        WaterDayRow dayRow = new WaterDayRow();
        dayRow.setWaterDayId(md5(deviceCode + "|" + new SimpleDateFormat("yyyy-MM-dd").format(dayZero)));
        dayRow.setClientAddress(deviceCode);
        dayRow.setIntegratedFlux(safeScale2(integratedTotal));
        dayRow.setAmountWater(dayAmount);
        dayRow.setAcquisitionTime(dayZero);
        dayRow.setCreateTime(new Date());
        waterRowDao.insertDay(dayRow); // ON DUPLICATE 覆盖

        // ===== 月表（若是每月 1 日）=====
        Calendar c = Calendar.getInstance();
        c.setTime(dayZero);
        if (c.get(Calendar.DAY_OF_MONTH) == 1) {
            Date monthZero = firstDayOfMonthZero(dayZero);
            Date prevMonthZero = firstDayOfPrevMonthZero(dayZero);

            WaterMonthRow prevMonth = waterRowDao.selectMonthByAddrAndTime(deviceCode, prevMonthZero);

            BigDecimal monthAmount = null;
            if (integratedTotal != null && prevMonth != null && prevMonth.getIntegratedFlux() != null) {
                monthAmount = integratedTotal.subtract(prevMonth.getIntegratedFlux()).setScale(2, RoundingMode.HALF_UP);
                if (monthAmount.signum() < 0) monthAmount = null;
            }

            WaterMonthRow monthRow = new WaterMonthRow();
            monthRow.setWaterMonthId(md5(deviceCode + "|" + new SimpleDateFormat("yyyy-MM").format(monthZero)));
            monthRow.setClientAddress(deviceCode);
            monthRow.setIntegratedFlux(safeScale2(integratedTotal));
            monthRow.setAmountWater(monthAmount);
            monthRow.setAcquisitionTime(monthZero);
            monthRow.setCreateTime(new Date());
            waterRowDao.insertMonth(monthRow); // ON DUPLICATE 覆盖
        }
    }

    // 同月“最新一条”
    private WaterRow selectLastByCodeSameMonth(String deviceCode) {
        WaterRow probe = new WaterRow();
        probe.setWaterCode(deviceCode);
        return waterRowDao.selectLastByCode(probe);
    }

    // ===== 工具 =====

    private static BigDecimal bd(double v, int scale) {
        return new BigDecimal(v).setScale(scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal safeScale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static Date truncateToHour(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static Date truncateToDay(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static Date firstDayOfMonthZero(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static Date firstDayOfPrevMonthZero(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.add(Calendar.MONTH, -1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static Date addHours(Date d, int hours) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.add(Calendar.HOUR_OF_DAY, hours);
        return c.getTime();
    }

    private static Date addDays(Date d, int days) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.add(Calendar.DAY_OF_MONTH, days);
        return c.getTime();
    }

    private static boolean isMidnight(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.HOUR_OF_DAY) == 0;
    }

    private static int hoursBetween(Date startHour, Date endHour) {
        long diff = truncateToHour(endHour).getTime() - truncateToHour(startHour).getTime();
        return (int) Math.max(0, diff / 3600000L);
    }

    private static String fmtHour(Date d) {
        return new SimpleDateFormat("yyyy-MM-dd HH").format(d);
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(Charset.forName("UTF-8")));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return s;
        }
    }

    /** 以 GBK 字节长度截断，避免超过列宽（HEX/ASCII 不会乱码） */
    private static String truncateByGbk(String s, int maxLen) {
        if (s == null) return null;
        byte[] b = s.getBytes(Charset.forName("GBK"));
        if (b.length <= maxLen) return s;
        return new String(b, 0, maxLen, Charset.forName("GBK"));
    }
}
