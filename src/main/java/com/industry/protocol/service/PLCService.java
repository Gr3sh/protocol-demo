package com.industry.protocol.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.serotonin.modbus4j.ModbusFactory;
import com.serotonin.modbus4j.ModbusMaster;
import com.serotonin.modbus4j.ip.IpParameters;
import com.serotonin.modbus4j.msg.WriteRegisterRequest;
import com.serotonin.modbus4j.msg.WriteRegisterResponse;
import com.serotonin.modbus4j.msg.ReadHoldingRegistersRequest;
import com.serotonin.modbus4j.msg.ReadHoldingRegistersResponse;

import java.util.*;
import java.util.function.Consumer;

@Service
public class PLCService {

    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final List<PLCRegister> registers = new ArrayList<>();
    private static final String plcIp = "192.168.174.1";
    private static final int port = 502;

    private static ModbusMaster master;

    public PLCService() {
        registers.add(new PLCRegister("aboveboxtopack", 0));
        registers.add(new PLCRegister("bookmarktopack", 1));
        registers.add(new PLCRegister("underboxtopack", 2));
        registers.add(new PLCRegister("packrun", 3));
        registers.add(new PLCRegister("packproducttoline", 4));
        registers.add(new PLCRegister("ackaboveboxtopack", 30));
        registers.add(new PLCRegister("ackbookmarktopack", 31));
        registers.add(new PLCRegister("ackunderboxtopack", 32));
        registers.add(new PLCRegister("ackpackrun", 33));
        registers.add(new PLCRegister("ackpackproducttoline", 34));
        registers.add(new PLCRegister("ackpackstatus", 47));
    }

    public static int getAddressByTag(String tag) {
        for (PLCRegister reg : registers) {
            if (reg.tag.equals(tag)) { return reg.address; }
        }
        return -1;
    }

    public static String getTagByAddress(int address) {
        for (PLCRegister reg : registers) {
            if (reg.address == address) { return reg.tag; }
        }
        return "error";
    }

    public void initPLC(String plcIp, int port) {
        IpParameters params = new IpParameters();
        params.setHost(plcIp);
        params.setPort(port);

        try {
            ModbusFactory factory = new ModbusFactory();
            master = factory.createTcpMaster(params, true);
            master.init();
            System.out.println("PLC 连接初始化成功喵～");
        } catch (Exception e) {
            System.out.println("PLC初始化异常: " + e);
        }
    }

    public void handlePLCMessage(String jsonMessage) {
        try {
            // 初始化PLC通信
            if (master == null) {initPLC(plcIp, port);}

            // 接收消息并解析
            JsonNode root = objectMapper.readTree(jsonMessage);
            JsonNode dataArray = root.path("data").get(0);

            String sbid = root.path("sbid").asText();
            int cmd = root.path("cmd").asInt();

            String tag = dataArray.path("tag").asText();
            int value = dataArray.path("value").asInt();
            int registerAddress = getAddressByTag(tag);

            // 启动监听对应寄存器和ack寄存器数值
            System.out.println("已启动监听寄存器: " + registerAddress);
            listenRegister(1, registerAddress, 500,(newValue) -> {
                changePLCStatus(registerAddress + 30, 1);
            });

            System.out.println("已启动监听寄存器: " + registerAddress + 30);
            listenRegister(1, registerAddress + 30, 500,(newValue) -> {
                changePLCStatus(registerAddress, 0);
                sendDigitalTwinMessage(makeMessage(registerAddress, 0));
                try {
                    Thread.sleep(15 * 1000);
                } catch (InterruptedException e) {
                    System.out.println("睡眠异常: " + e);
                }

                changePLCStatus(47, registerAddress + 1);
                sendDigitalTwinMessage(makeMessage(47, registerAddress));
            });

            // 通知PLC更改寄存器
            changePLCStatus(registerAddress, value);

        } catch (Exception e) {
            System.out.println("解析异常: " + e);
        }
    }

    public static void changePLCStatus(int registerAddress, int value) {
        try {
            int slaveId = 1;

            WriteRegisterRequest request = new WriteRegisterRequest(slaveId, registerAddress, value);
            WriteRegisterResponse response = (WriteRegisterResponse) master.send(request);

            if (response.isException()) {
                System.out.println("写寄存器异常: " + response.getExceptionMessage());
            } else {
                System.out.println("寄存器 tag: " + getTagByAddress(registerAddress) + "address: " + registerAddress + " 已写入 -> " + value);
            }
        } catch (Exception e) {
            System.out.println("修改寄存器异常: " + e);
        }
    }

    public static void sendDigitalTwinMessage(String messageNode) {
        try {
            String url = "http://localhost:8081/api/digital/receive";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            ObjectNode json = objectMapper.createObjectNode();
            json.put("message", messageNode);
            json.put("type", "002");

            System.out.println("输出消息： " + json);
            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(json), headers);
            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            System.out.println("JSON 处理异常: " + e);
        } catch (Exception e) {
            System.out.println("发送异常: " + e);
        }
    }

    public String makeMessage(int address, int pre) {
        ObjectNode newMessage = objectMapper.createObjectNode();
        newMessage.put("type", "002");

        ArrayNode newDataArray = objectMapper.createArrayNode();

        ObjectNode ackNode = objectMapper.createObjectNode();
        if (address == 47) {
            ackNode.put("tag", getTagByAddress(address));
            ackNode.put("value", pre + 1);
        } else {
            ackNode.put("tag", getTagByAddress(address + 30));
            ackNode.put("value", 1);
        }
        newDataArray.add(ackNode);

        newMessage.set("datas", newDataArray);

        return newMessage.toString();
    }

    public void listenRegister(int slaveId, int addresses, int pollIntervalMs, Consumer<Integer> callback) {
        new Thread(() -> {
            int lastValue = -1;

            while (true) {
                try {
                    ReadHoldingRegistersRequest request = new ReadHoldingRegistersRequest(slaveId, addresses, 1);
                    ReadHoldingRegistersResponse response = (ReadHoldingRegistersResponse) master.send(request);

                    if (!response.isException()) {
                        int currentValue = response.getShortData()[0];

                        if (lastValue != currentValue && currentValue == 1) {
                            callback.accept(currentValue);
                        }

                        lastValue = currentValue;
                    } else {
                        System.out.println("读取异常: " + response.getExceptionMessage());
                    }
                    Thread.sleep(pollIntervalMs);
                } catch (Exception e) {
                    System.out.println("监听异常: " + e);
                }
            }
        }).start();
    }
}
