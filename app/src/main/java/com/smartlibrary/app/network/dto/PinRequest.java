package com.smartlibrary.app.network.dto;

/** PIN chỉ đi qua HTTPS tới Backend, không lưu trên thiết bị. */
public class PinRequest {
    public final String pin;

    public PinRequest(String pin) { this.pin = pin; }
}
