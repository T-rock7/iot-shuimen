package org.example.background.condition;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;

import org.apache.ibatis.jdbc.SQL;
import org.example.background.entity.WaterDayRow;
import org.example.background.entity.WaterMonthRow;
import org.example.background.entity.WaterRow;
import org.example.socket.utils.FieldUtils;
import org.springframework.cglib.beans.BeanMap;

public class WaterRowCondition {

    /** 按当前时间切分月份（yyyy-MM-dd -> [yyyy, MM, dd]） */
    public String[] splitTime() {
        Date date = new Date();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        return sdf.format(date).split("-");
    }

    /** INSERT：写入 water_data_yyyyMM（仅插非空字段，避免列错位） */
    public String insert(WaterRow r) {
        String[] date = splitTime();
        SQL sql = new SQL();
        sql.INSERT_INTO("water_data_" + date[0] + date[1]);

        BeanMap beanMap = BeanMap.create(r);
        for (Object keyObj : beanMap.keySet()) {
            if (keyObj == null) continue;
            String prop = String.valueOf(keyObj);
            if ("class".equals(prop)) continue;

            Object val = beanMap.get(prop);
            if (val == null) continue; // 只插非空

            String column = FieldUtils.camelToLines(prop); // 驼峰→下划线
            sql.VALUES(column, "#{" + prop + "}");
        }
        return sql.toString();
    }

    /** UPDATE：仅更新非空字段；主键用 water_id */
    public String updateByPrimaryKey(WaterRow r) {
        String[] date = splitTime();
        SQL sql = new SQL();
        sql.UPDATE("water_data_" + date[0] + date[1]);

        BeanMap beanMap = BeanMap.create(r);
        for (Object keyObj : beanMap.keySet()) {
            if (keyObj == null) continue;
            String prop = String.valueOf(keyObj);
            if ("class".equals(prop)) continue;
            if ("waterId".equals(prop)) continue; // 主键不更新

            Object val = beanMap.get(prop);
            if (val == null) continue;

            String column = FieldUtils.camelToLines(prop);
            sql.SET(column + " = #{" + prop + "}");
        }
        sql.WHERE("water_id = #{waterId}");
        return sql.toString();
    }

    /** SELECT：按 water_code + acquisition_time 查是否已有（Limit 1） */
    public String selectByCodeAndTime(WaterRow r) {
        String[] date = splitTime();
        SQL sql = new SQL();
        sql.SELECT("*");
        sql.FROM("water_data_" + date[0] + date[1]);
        sql.WHERE("water_code = #{waterCode}");
        sql.WHERE("acquisition_time = #{acquisitionTime}");
        sql.ORDER_BY("create_time");
        return sql.toString() + " LIMIT 1";
    }

    /** SELECT：同月“该设备最新一条”（用于补录和推导当前小时增量） */
    public String selectLastByCode(WaterRow r) {
        String[] date = splitTime();
        SQL sql = new SQL();
        sql.SELECT("*");
        sql.FROM("water_data_" + date[0] + date[1]);
        sql.WHERE("water_code = #{waterCode}");
        sql.ORDER_BY("acquisition_time DESC");
        return sql.toString() + " LIMIT 1";
    }



    // Provider 内部
    public String updateDeviceTime() {
        SQL sql = new SQL();
        sql.UPDATE("pro_device");
        sql.SET("update_time = NOW()");
        sql.SET("r1 = #{battery}");
        sql.WHERE("bianhao = #{deviceCode}");  // 或者 device_code
        return sql.toString();
    }



    // ===== 天/月 聚合 =====

    private String dayTableByYear(Date acquisitionTime) {
        SimpleDateFormat yfmt = new SimpleDateFormat("yyyy");
        String y = (acquisitionTime == null) ? yfmt.format(new Date()) : yfmt.format(acquisitionTime);
        return "water_day_data_" + y;
    }

    /** 天表 INSERT（带 ON DUPLICATE） */
    public String insertDay(WaterDayRow d) {
        String table = dayTableByYear(d.getAcquisitionTime());
        SQL sql = new SQL();
        sql.INSERT_INTO(table);
        sql.VALUES("water_day_id", "#{waterDayId}");
        sql.VALUES("client_address", "#{clientAddress}");
        sql.VALUES("integrated_flux", "#{integratedFlux}");
        sql.VALUES("amount_water", "#{amountWater}");
        sql.VALUES("water_rate", "#{waterRate}");
        sql.VALUES("price", "#{price}");
        sql.VALUES("acquisition_time", "#{acquisitionTime}");
        sql.VALUES("create_time", "#{createTime}");
        sql.VALUES("remark1", "#{remark1}");
        sql.VALUES("remark2", "#{remark2}");
        sql.VALUES("remark3", "#{remark3}");
        sql.VALUES("remark4", "#{remark4}");
        sql.VALUES("remark5", "#{remark5}");
        String onDup = " ON DUPLICATE KEY UPDATE " +
                "integrated_flux=VALUES(integrated_flux)," +
                "amount_water=VALUES(amount_water)," +
                "water_rate=VALUES(water_rate)," +
                "price=VALUES(price)," +
                "acquisition_time=VALUES(acquisition_time)," +
                "create_time=NOW()";
        return sql.toString() + onDup;
    }

    /** 天表 SELECT（动态年表） */
    @SuppressWarnings("unchecked")
    public String selectDayByAddrAndTime(Map<String, Object> params) {
        String clientAddress = (String) params.get("clientAddress");
        Date acquisitionTime = (Date) params.get("acquisitionTime");
        String table = dayTableByYear(acquisitionTime);
        return "SELECT * FROM " + table +
                " WHERE client_address = #{clientAddress} AND acquisition_time = #{acquisitionTime} LIMIT 1";
    }

    /** 月表 INSERT（固定表名） */
    public String insertMonth(WaterMonthRow m) {
        SQL sql = new SQL();
        sql.INSERT_INTO("water_month_data");
        sql.VALUES("water_month_id", "#{waterMonthId}");
        sql.VALUES("client_address", "#{clientAddress}");
        sql.VALUES("integrated_flux", "#{integratedFlux}");
        sql.VALUES("amount_water", "#{amountWater}");
        sql.VALUES("water_rate", "#{waterRate}");
        sql.VALUES("price", "#{price}");
        sql.VALUES("acquisition_time", "#{acquisitionTime}");
        sql.VALUES("create_time", "#{createTime}");
        sql.VALUES("remark1", "#{remark1}");
        sql.VALUES("remark2", "#{remark2}");
        sql.VALUES("remark3", "#{remark3}");
        sql.VALUES("remark4", "#{remark4}");
        sql.VALUES("remark5", "#{remark5}");
        String onDup = " ON DUPLICATE KEY UPDATE " +
                "integrated_flux=VALUES(integrated_flux)," +
                "amount_water=VALUES(amount_water)," +
                "water_rate=VALUES(water_rate)," +
                "price=VALUES(price)," +
                "acquisition_time=VALUES(acquisition_time)," +
                "create_time=NOW()";
        return sql.toString() + onDup;
    }

    /** 月表 SELECT */
    @SuppressWarnings("unchecked")
    public String selectMonthByAddrAndTime(Map<String, Object> params) {
        return "SELECT * FROM water_month_data " +
                "WHERE client_address = #{clientAddress} AND acquisition_time = #{acquisitionTime} LIMIT 1";
    }


}
