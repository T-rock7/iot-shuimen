package org.example.mqtt;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class WaterGateMqttParser {

    private static final Logger log = LoggerFactory.getLogger(WaterGateMqttParser.class);

    public static class MqttParsedData {
        public String deviceCode;
        public String channel;
        public String type;
        public double total;
        public double delta;
        public int battery ;
    }

    public MqttParsedData parse(String hex) {
        if (hex == null || hex.length() < 20) return null;
        hex = hex.toUpperCase().replaceAll("\\s+","");

        MqttParsedData result = new MqttParsedData();
        result.total = -1;

        int pos = hex.indexOf("09F3");
        if (pos == -1) return null;

        try {
            result.channel = hex.substring(pos + 4, pos + 6);
            result.type    = hex.substring(pos + 6, pos + 8);

            String valZhHex  = hex.substring(pos + 8,  pos + 12); // 小数部分
            String valIntHex = hex.substring(pos + 12, pos + 16); // 整数部分

            double a = bcdToInt(valZhHex);
            double b = bcdToInt(valIntHex);
            result.total = b + a / 10000.0;
            result.delta = result.total;

            log.info("解析成功 → channel={}, type={}, value={}",
                    result.channel, result.type, result.total);

            // 解析电池
            int batteryIdx = hex.indexOf("0175");
            if (batteryIdx != -1 && hex.length() >= batteryIdx + 6) {
                result.battery = Integer.parseInt(
                        hex.substring(batteryIdx + 4, batteryIdx + 6), 16);
            }

        } catch (Exception e) {
            log.error("解析异常: {}", e.getMessage(), e);
            return null;
        }

        return result.total >= 0 ? result : null;
    }

    private int bcdToInt(String hex) {
        int value = 0;
        for (int i = 0; i < hex.length(); i += 2) {
            int byteVal = Integer.parseInt(hex.substring(i, i + 2), 16);
            int high = (byteVal >> 4) & 0xF;
            int low = byteVal & 0xF;
            value = value * 10 + high;
            value = value * 10 + low;
        }
        return value;
    }


}
