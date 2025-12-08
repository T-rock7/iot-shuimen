package org.example.mqtt;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Component
public class WaterGateMqttParser {

    private static final Logger log = LoggerFactory.getLogger(WaterGateMqttParser.class);

    public static class MqttParsedData {
        public String deviceCode;
        public String channel;
        public String type;
        public double total;
        public double delta;
        public int battery = -1;
        public Date sampleTime;
    }

    /** 兼容老接口：只取第一条 */
    public MqttParsedData parse(String hex) {
        List<MqttParsedData> list = parseMulti(hex);
        return (list == null || list.isEmpty()) ? null : list.get(0);
    }

    /** 一条报文中解析多条 07EF + 09F3 数据 */
    public List<MqttParsedData> parseMulti(String hex) {
        List<MqttParsedData> resultList = new ArrayList<>();
        if (hex == null || hex.length() < 20) {
            return resultList;
        }
        String data = hex.toUpperCase().replaceAll("\\s+", "");

        int pos = 0;
        while (pos < data.length()) {
            // ===== 1) 时间戳块 =====
            int tsIdx = data.indexOf("07EF", pos);
            if (tsIdx == -1 || tsIdx + 12 > data.length()) {
                break;
            }

            String tsHex = data.substring(tsIdx + 4, tsIdx + 12);
            Date sampleTime = null;
            try {
                long epochSecondsUtc = littleEndianUnsignedInt(tsHex);
                long epochMillisLocal = (epochSecondsUtc + 8L * 3600L) * 1000L;
                sampleTime = new Date(epochMillisLocal);
            } catch (Exception e) {
                log.warn("时间戳解析失败 tsHex={}，err={}", tsHex, e.getMessage());
            }

            int nextTsIdx = data.indexOf("07EF", tsIdx + 4);
            int blockEnd = (nextTsIdx == -1 ? data.length() : nextTsIdx);

            // ===== 2) 在当前时间戳块内找 09F3 =====
            int f3Idx = data.indexOf("09F3", tsIdx);
            if (f3Idx == -1 || f3Idx >= blockEnd) {
                // 当前 07EF 块里没有 09F3，跳到下一个块
                pos = (nextTsIdx == -1 ? data.length() : nextTsIdx);
                continue;
            }

            // 09F3 + ch(1B) + type(1B) + zh(2B) + int(2B) = 4 + 2 + 2 + 4 + 4 = 16 hex
            if (f3Idx + 4 + 12 > blockEnd) {
                log.warn("09F3 段长度不足，idx={} blockEnd={}", f3Idx, blockEnd);
                pos = (nextTsIdx == -1 ? data.length() : nextTsIdx);
                continue;
            }

            try {
                MqttParsedData d = new MqttParsedData();

                d.channel = data.substring(f3Idx + 4, f3Idx + 6);
                d.type    = data.substring(f3Idx + 6, f3Idx + 8);

                String valZhHex  = data.substring(f3Idx + 8,  f3Idx + 12); // 小数部分 BCD
                String valIntHex = data.substring(f3Idx + 12, f3Idx + 16); // 整数部分 BCD

                double a = bcdToInt(valZhHex);
                double b = bcdToInt(valIntHex);
                d.total = b + a / 10000.0;
                d.delta = d.total;
                d.sampleTime = sampleTime;

                // ===== 3) 当前块内找电池 0175XX =====
                int powerIdx = data.indexOf("0175", f3Idx);
                if (powerIdx != -1 && powerIdx < blockEnd && powerIdx + 6 <= data.length()) {
                    String pHex = data.substring(powerIdx + 4, powerIdx + 6);
                    d.battery = Integer.parseInt(pHex, 16);
                } else {
                    d.battery = -1;
                }

                log.info("解析成功 → channel={}, type={}, value={}, battery={}, sampleTime={}",
                        d.channel, d.type, d.total, d.battery,
                        (d.sampleTime != null ? d.sampleTime : "null"));

                resultList.add(d);

            } catch (Exception e) {
                log.error("块内解析异常: {}", e.getMessage(), e);
            }

            // 跳到下一时间戳块
            pos = (nextTsIdx == -1 ? data.length() : nextTsIdx);
        }

        return resultList;
    }

    /** BCD 转 int，例如 "1234" -> 1234 */
    private int bcdToInt(String hex) {
        int value = 0;
        for (int i = 0; i < hex.length(); i += 2) {
            int byteVal = Integer.parseInt(hex.substring(i, i + 2), 16);
            int high = (byteVal >> 4) & 0xF;
            int low  = byteVal & 0xF;
            value = value * 10 + high;
            value = value * 10 + low;
        }
        return value;
    }

    /** 4 字节小端无符号整数 */
    private long littleEndianUnsignedInt(String hex8) {
        if (hex8 == null || hex8.length() != 8) {
            throw new IllegalArgumentException("hex8 长度必须为 8，当前=" + hex8);
        }
        long b0 = Integer.parseInt(hex8.substring(0, 2), 16);
        long b1 = Integer.parseInt(hex8.substring(2, 4), 16);
        long b2 = Integer.parseInt(hex8.substring(4, 6), 16);
        long b3 = Integer.parseInt(hex8.substring(6, 8), 16);
        return (b0) | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }
}
