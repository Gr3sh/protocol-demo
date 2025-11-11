package com.industry.protocol.controller;

import com.industry.protocol.model.MessageDTO;
import com.industry.protocol.service.PLCService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import com.serotonin.modbus4j.ModbusMaster;

@RestController
@RequestMapping("/message")
public class MessageController {

    @Autowired
    private PLCService plcService;

    @PostMapping("/receive")
    public void receiveMessage(@RequestBody MessageDTO messageDTO) {
        System.out.println("收到消息: " + messageDTO.getMessage());
        plcService.handlePLCMessage(messageDTO.getMessage());
    }
}