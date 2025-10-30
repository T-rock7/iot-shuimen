package org.example.socket;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import org.example.background.service.WaterSerialIngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.net.InetSocketAddress;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Sharable
public class BootNettyUdpUnifiedHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private static final Logger log = LoggerFactory.getLogger(BootNettyUdpUnifiedHandler.class);


    @Resource
    private WaterSerialIngestService serialIngestService;

    // 记录各设备上次累计量，便于算增量（内存态，重启会清空）
    private final Map<String, Double> lastTotalByDev = new ConcurrentHashMap<>();

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket pkt) {
        ByteBuf buf = pkt.content();
        byte[] frame = new byte[buf.readableBytes()];
        buf.getBytes(0, frame);

        if (log.isInfoEnabled()) {
            log.info("【水门UDP】RECV {}B from {} ->\n{}",
                    frame.length, pkt.sender(),
                    ByteBufUtil.prettyHexDump(Unpooled.wrappedBuffer(frame)));
        }

        final String clientIp = ((InetSocketAddress) pkt.sender()).getAddress().getHostAddress();


        // 2) 水门 Modbus-RTU 响应帧（01 03 ... CRC）
        if (isModbusRtuResponse(frame)) {
            try {
                ModbusParsed p = parseWaterGate(frame);
                if (p != null) {
                    // 设备编号：可用来源 IP + 从站地址 或网关映射；按需替换
                    String deviceCode = "WATERGATE_S" + p.slaveId;
                    double last = lastTotalByDev.getOrDefault(deviceCode, -1.0);
                    double delta = (last < 0) ? 0.0 : Math.max(0.0, p.total - last);
                    lastTotalByDev.put(deviceCode, p.total);

                    serialIngestService.saveFromSerial(deviceCode, p.total,delta,toHex(frame),clientIp);
                    log.info("【UDP/MODBUS】{} 累计={} 增量={}，入库完成",
                            deviceCode, format2(p.total), format3(delta));
                } else {
                    log.warn("【UDP/MODBUS】解析失败");
                }
            } catch (Exception e) {
                log.error("【UDP/MODBUS】解析/入库异常：{}", e.getMessage(), e);
            }
            return;
        }

        log.warn("【UDP】未知帧，首字节=0x{}", String.format("%02X", frame[0]));
    }

    // ===== Modbus-RTU 识别与解析（按你 Demo 逻辑：取第3~6字节4B BCD 为累计量，保留2位） =====
    private boolean isModbusRtuResponse(byte[] f) {
        if (f == null || f.length < 7) return false;
        int len = f.length;
        if (len < 9) return false;
        // CRC16-MODBUS 校验
        int crcCalc = crc16Modbus(f, 0, len - 2);
        int crcFrame = (f[len - 2] & 0xFF) | ((f[len - 1] & 0xFF) << 8);
        return (f[1] == 0x03) && (crcCalc == crcFrame);
    }

    private static class ModbusParsed {
        int slaveId;
        double total;
    }

    private ModbusParsed parseWaterGate(byte[] f) {
        int slave = f[0] & 0xFF;
        int byteCount = f[2] & 0xFF;
        if (byteCount < 4 || f.length < 3 + byteCount + 2) return null;

        // 取 data[0..3] 共4字节作为 BCD 累计量（和你串口 Demo 一致）
        byte[] bcd4 = new byte[4];
        System.arraycopy(f, 3, bcd4, 0, 4);
        double total = parseBCD(bcd4, 2); // 小数2位

        ModbusParsed p = new ModbusParsed();
        p.slaveId = slave;
        p.total = total;
        return p;
    }

    // ===== 共用工具 =====
    private static String toHex(byte[] a) {
        StringBuilder sb = new StringBuilder(a.length * 2);
        for (byte b : a) sb.append(String.format("%02x", b));
        return sb.toString();
    }
    private static String format2(double v){ return String.format("%.2f", v); }
    private static String format3(double v){ return String.format("%.3f", v); }

    private static double parseBCD(byte[] data, int decimalDigits) {
        long v = 0;
        for (byte b : data) {
            v = v * 100 + ((b >> 4) & 0x0F) * 10 + (b & 0x0F);
        }
        return v / Math.pow(10, decimalDigits);
    }

    /** CRC16-MODBUS，多项式 0xA001，低字节在前 */
    private static int crc16Modbus(byte[] buf, int off, int len) {
        int crc = 0xFFFF;
        for (int i = 0; i < len; i++) {
            crc ^= (buf[off + i] & 0xFF);
            for (int j = 0; j < 8; j++) {
                if ((crc & 0x0001) != 0) crc = (crc >>> 1) ^ 0xA001;
                else crc = (crc >>> 1);
            }
        }
        return crc & 0xFFFF;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("【UDP】通道异常", cause);
    }
}
