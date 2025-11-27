package org.example.background.dao;

import org.apache.ibatis.annotations.*;
import org.example.background.condition.WaterRowCondition;
import org.example.background.entity.WaterDayRow;
import org.example.background.entity.WaterMonthRow;
import org.example.background.entity.WaterRow;

import java.util.Date;

@Mapper
public interface WaterRowDao {

    @InsertProvider(type = WaterRowCondition.class, method = "insert")
    int insert(WaterRow r);

    @UpdateProvider(type = WaterRowCondition.class, method = "updateByPrimaryKey")
    int updateByPrimaryKey(WaterRow r);

    @SelectProvider(type = WaterRowCondition.class, method = "selectByCodeAndTime")
    WaterRow selectByCodeAndTime(WaterRow r);

    /** 新增：同月最新一条（用于补录和推导当前小时增量） */
    @SelectProvider(type = WaterRowCondition.class, method = "selectLastByCode")
    WaterRow selectLastByCode(WaterRow r);


    @UpdateProvider(type = WaterRowCondition.class, method = "updateDeviceTime")
    int updateDeviceTime(@Param("deviceCode") String deviceCode, @Param("battery") int battery);

    // ===== 天表 =====
    @InsertProvider(type = WaterRowCondition.class, method = "insertDay")
    int insertDay(WaterDayRow d);

    @SelectProvider(type = WaterRowCondition.class, method = "selectDayByAddrAndTime")
    WaterDayRow selectDayByAddrAndTime(@Param("clientAddress") String clientAddress,
                                       @Param("acquisitionTime") Date acquisitionTime);

    // ===== 月表 =====
    @InsertProvider(type = WaterRowCondition.class, method = "insertMonth")
    int insertMonth(WaterMonthRow m);

    @SelectProvider(type = WaterRowCondition.class, method = "selectMonthByAddrAndTime")
    WaterMonthRow selectMonthByAddrAndTime(@Param("clientAddress") String clientAddress,
                                           @Param("acquisitionTime") Date acquisitionTime);

}
