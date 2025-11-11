package com.industry.protocol.service;

public class PLCRegister {
    public String tag;
    public int address;

    public PLCRegister(String tag, int address) {
        this.tag = tag;
        this.address = address;
    }
}
