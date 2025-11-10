package com.industry.protocol.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
public class PLCService {

    public void sendToPLC(String message) {
        // 解析 message -> 决定寄存器地址和值
        int registerAddress = parseRegister(message);
        int value = parseValue(message);

        // TODO: 使用 ModbusTCP 库写入 PLC 寄存器
        // 例如 modbus4j 写入示例

        // 模拟写入成功，发送状态给产线后端
        sendStatusToBackend(message);
    }

    private int parseRegister(String message) {
        // TODO: 根据动作解析寄存器地址
        return 100; // 示例
    }

    private int parseValue(String message) {
        // TODO: 根据动作解析要写入的值
        return 1; // 示例
    }

    private void sendStatusToBackend(String message) {
        String url = "http://localhost:8081/api/digital/receive";
        RestTemplate restTemplate = new RestTemplate();

        Map<String, Object> body = new HashMap<>();
        body.put("message", message);
        body.put("type", "002");

        restTemplate.postForEntity(url, body, String.class);
    }
}