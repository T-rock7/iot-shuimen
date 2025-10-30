// DruidProperties.java
package org.example.druid;

import com.alibaba.druid.spring.boot.autoconfigure.DruidDataSourceBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class DruidProperties {

    @Bean("primaryDataSource")
    @ConfigurationProperties(prefix = "spring.datasource.dynamic.datasource.primary")
    public DataSource primaryDataSource() {
        return DruidDataSourceBuilder.create().build();
    }

    @Bean
    @Primary
    public DataSource multipleDataSource(@Qualifier("primaryDataSource") DataSource primary) {
        DynamicDataSource ds = new DynamicDataSource();
        Map<Object, Object> targets = new HashMap<>();
        targets.put(DBTypeEnum.MASTER.getValue(), primary); // key = "master"
        ds.setTargetDataSources(targets);
        ds.setDefaultTargetDataSource(primary);             // 默认库
        return ds;
    }
}
