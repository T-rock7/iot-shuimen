package org.example.mqtt;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.example.background.service.WaterSerialIngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class MqttWaterGateListener implements MqttCallbackExtended {

    private static final Logger log = LoggerFactory.getLogger(MqttWaterGateListener.class);

    @Resource
    private WaterSerialIngestService serialIngestService;

    @Resource
    private WaterGateMqttParser mqttParser;

    @Value("${mqtt.url}")
    private String brokerUrl;

    @Value("${mqtt.client-id}")
    private String clientId;

    @Value("${mqtt.device-ids}")
    private String deviceIdsRaw;

    @Value("${mqtt.topic-template}")
    private String topicTemplate;

    /** 设备编号列表，例如 ["6772E02947270013", ...] */
    private List<String> deviceIds;

    private MqttClient client;

    @PostConstruct
    public void init() throws Exception {
        // 解析设备列表
        this.deviceIds = Arrays.stream(deviceIdsRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        client = new MqttClient(brokerUrl, clientId);

        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);   // 自动重连
        options.setCleanSession(true);         // 每次重连我们自己重新订阅
        client.setCallback(this);

        client.connect(options);
        log.info("MQTT客户端已发起连接，brokerUrl={}，clientId={}", brokerUrl, clientId);
        // 实际订阅放在 connectComplete() 中
    }

    /** 统一订阅所有设备的 uplink topic，初次连接和断线重连都会调用 */
    private void subscribeAll() throws Exception {
        if (deviceIds == null || deviceIds.isEmpty()) {
            log.warn("设备列表为空，跳过订阅");
            return;
        }
        for (String id : deviceIds) {
            String topic = topicTemplate.replace("{id}", id);
            client.subscribe(topic);
            log.info("MQTT订阅成功 → {}", topic);
        }
        log.info("MQTT监听已启动/恢复，共订阅 {} 台设备", deviceIds.size());
    }

    // ========== 回调实现 ==========

    /** 连接完成回调（包含首次连接和自动重连） */
    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        log.info("MQTT连接完成，reconnect={}，serverURI={}", reconnect, serverURI);
        try {
            subscribeAll();
        } catch (Exception e) {
            log.error("MQTT订阅失败：{}", e.getMessage(), e);
        }
    }

    /** 连接丢失回调 */
    @Override
    public void connectionLost(Throwable cause) {
        log.error("MQTT连接丢失：{}", cause != null ? cause.getMessage() : "未知错误", cause);
        // automaticReconnect=true，会自动重连，这里不用手动处理
    }

    /** 收到消息回调（核心） */
    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            byte[] payload = message.getPayload();
            if (payload == null || payload.length == 0) {
                log.warn("【MQTT收到空报文】topic={}", topic);
                return;
            }

            String hexStr = bytesToHex(payload).toUpperCase();
            log.info("【MQTT收到】topic={} HEX={}", topic, hexStr);

            // 一条报文可能包含多条 07EF+09F3 数据
            var parsedList = mqttParser.parseMulti(hexStr);
            if (parsedList == null || parsedList.isEmpty()) {
                log.warn("【MQTT解析失败或无有效数据】HEX={}", hexStr);
                return;
            }

            // topic 一般类似 uc/{deviceId}/uplink
            String[] parts = topic.split("/");
            String deviceCode = (parts.length > 1) ? parts[1] : topic;

            for (WaterGateMqttParser.MqttParsedData p : parsedList) {
                p.deviceCode = deviceCode;

                log.info("【解析成功】device={}, channel={}, type={}, value={}, battery={}, sampleTime={}, rawHex(省略)={}",
                        p.deviceCode, p.channel, p.type, p.total, p.battery,
                        p.sampleTime != null ? p.sampleTime : "null",
                        hexStr.length() > 80 ? hexStr.substring(0, 80) + "..." : hexStr);

                int channelIndex = 0;
                try {
                    channelIndex = Integer.parseInt(p.channel, 16); // "00" -> 0, "01" -> 1
                } catch (Exception ignore) {}

                // 将 sampleTime 传给入库服务
                serialIngestService.saveFromSerial(
                        p.deviceCode,
                        p.total,
                        p.delta,
                        p.battery,
                        hexStr,
                        topic,
                        channelIndex,
                        p.sampleTime
                );
            }

        } catch (Exception e) {
            log.error("【MQTT处理异常】", e);
        }
    }

    /** 发送完成（这里只做订阅，不发消息，可以空实现） */
    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
        // no-op
    }

    // ========== 工具方法 ==========

    private String bytesToHex(byte[] bytes) {
        final StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
