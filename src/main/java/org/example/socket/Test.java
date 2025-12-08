package org.example.socket;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

public class Test {

    // ===== 按你现场情况修改这几个常量 =====
    // 1. Broker 地址（如果你 application.yml 里是 mqtt.url=tcp://111.229.30.246:10086，就写一样的）
    private static final String BROKER_URL = "tcp://111.229.30.246:10086";

    // 2. 测试用 clientId，随便起一个，不要和线上 listener 的 clientId 冲突
    private static final String CLIENT_ID  = "watermeter_test_sender";

    // 3. topic，要和监听端订阅的一致，例如：uc/6772E02947270013/uplink
    private static final String TOPIC      = "uc/6772E02947270013/uplink";

    // 4. 你要发送的报文 HEX（中间不要空格，如果有可以保留，程序会去掉）
    private static final String HEX_PAYLOAD =
            "02000100840008550030313031303130303637373245303239343732373030313338363739363930373235353830363534363030383636353631303739363338393836303445363139323339313131373936330F003307EFF544316909F300850072000001754D07EF4D47316909F300850072000001754D07EFA549316909F300850072000001754D";

    public static void main(String[] args) throws Exception {
        // 把 HEX 转成字节数组（设备真实发的就是字节）
        byte[] payload = hexToBytes(HEX_PAYLOAD);

        System.out.println("准备发送 MQTT 报文：");
        System.out.println("Broker = " + BROKER_URL);
        System.out.println("Topic  = " + TOPIC);
        System.out.println("HEX    = " + HEX_PAYLOAD);
        System.out.println("Bytes length = " + payload.length);

        // 创建 MQTT 客户端
        MqttClient client = new MqttClient(BROKER_URL, CLIENT_ID, new MemoryPersistence());

        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(false);
        options.setCleanSession(true);

        client.connect(options);
        System.out.println("MQTT 已连接");

        // 构造消息
        MqttMessage message = new MqttMessage(payload);
        message.setQos(0); // 一般采集用 QoS0 即可

        // 发布
        client.publish(TOPIC, message);
        System.out.println("消息已发送");

        // 稍微等一下，避免程序太快退出
        Thread.sleep(1000L);

        client.disconnect();
        client.close();
        System.out.println("MQTT 已断开，测试结束");
    }

    /**
     * 十六进制字符串转字节数组
     * 支持中间有空格，例如 "02 00 01 00 ..."
     */
    private static byte[] hexToBytes(String hex) {
        if (hex == null) {
            return new byte[0];
        }
        String cleanHex = hex.replaceAll("\\s+", "");
        int len = cleanHex.length();
        if (len % 2 != 0) {
            throw new IllegalArgumentException("HEX 字符串长度必须是偶数: " + cleanHex);
        }
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) Integer.parseInt(cleanHex.substring(i, i + 2), 16);
        }
        return out;
    }
}
