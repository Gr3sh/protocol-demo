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

@Service
public class PLCService {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    public void handlePLCMessage(String jsonMessage) {
        try {
            JsonNode root = objectMapper.readTree(jsonMessage);
            String sbid = root.path("sbid").asText();
            int cmd = root.path("cmd").asInt();
            JsonNode dataArray = root.path("data");

            ObjectNode newMessage = objectMapper.createObjectNode();
            newMessage.put("type", "002");

            ArrayNode newDataArray = objectMapper.createArrayNode();

            // 新增一条 data，例如 ackaboveboxtopack
            ObjectNode ackNode = objectMapper.createObjectNode();
            ackNode.put("tag", "ackaboveboxtopack");
            ackNode.put("value", 1);
            newDataArray.add(ackNode);

            newMessage.set("datas", newDataArray);

            sendDigitalTwinMessage(newMessage.toString());
        } catch (Exception e) {
            System.out.println("出现异常: " + e);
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

            System.out.println(json);
            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(json), headers);
            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

            changePLCStatus();

        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            System.out.println("JSON 处理异常: " + e);
        } catch (Exception e) {
            System.out.println("发送异常: " + e);
        }
    }

    public static void changePLCStatus() {
        try {
            IpParameters params = new IpParameters();
            params.setHost("127.0.0.1");
            params.setPort(502);

            ModbusFactory factory = new ModbusFactory();
            ModbusMaster master = factory.createTcpMaster(params, true);
            master.init();

            int slaveId = 1;
            int registerAddress = 0;
            int value = 1;

            WriteRegisterRequest request = new WriteRegisterRequest(slaveId, registerAddress, value);
            WriteRegisterResponse response = (WriteRegisterResponse) master.send(request);

            if (response.isException()) {
                System.out.println("写寄存器异常: " + response.getExceptionMessage());
            } else {
                System.out.println("寄存器 " + registerAddress + " 已写入 " + value);
            }

            master.destroy();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}git