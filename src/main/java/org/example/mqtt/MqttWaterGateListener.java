package org.example.mqtt;

import org.eclipse.paho.client.mqttv3.*;
import org.example.background.service.WaterSerialIngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.util.Arrays;
import java.util.List;

@Component
public class MqttWaterGateListener implements MqttCallback {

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

    private MqttClient client;

    @PostConstruct
    public void init() throws Exception {
        client = new MqttClient(brokerUrl, clientId);
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
        client.setCallback(this);
        client.connect(options);

        List<String> deviceIds = Arrays.asList(deviceIdsRaw.split(","));
        for (String id : deviceIds) {
            String topic = topicTemplate.replace("{id}", id.trim());
            client.subscribe(topic);
            log.info("MQTT订阅成功 → {}", topic);
        }
        log.info("MQTT监听已启动，共订阅 {} 台设备", deviceIds.size());
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            if (message.getPayload() == null || message.getPayload().length == 0) {
                log.warn("【MQTT收到空报文】topic={}", topic);
                return;
            }
            String hexStr = bytesToHex(message.getPayload()).toUpperCase();
            log.info("【MQTT收到】topic={} HEX={}", topic, hexStr);

            WaterGateMqttParser.MqttParsedData p = mqttParser.parse(hexStr);
            if (p != null && p.total >= 0) {
                p.deviceCode = topic.split("/")[1];

                log.info("【解析成功】device={}, channel={}, type={}, value={}, battery={}% rawHex={}",
                        p.deviceCode, p.channel, p.type, p.total, p.battery, hexStr);

                serialIngestService.saveFromSerial(
                        p.deviceCode,
                        p.total,
                        p.delta,
                        p.battery,
                        hexStr,
                        topic,
                        Integer.parseInt(p.channel, 16)
                );
            } else {
                log.warn("【MQTT解析失败】HEX={}", hexStr);
            }
        } catch (Exception e) {
            log.error("【MQTT处理异常】", e);
        }
    }

    private String bytesToHex(byte[] bytes) {
        final StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02X", b));
        return sb.toString();
    }

    @Override
    public void connectionLost(Throwable cause) {
        log.error("MQTT连接丢失：{}", cause != null ? cause.getMessage() : "未知错误");
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {}
}
