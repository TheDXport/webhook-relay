package com.xin.webhookrelay.delivery;

public record DeliveryResult(Integer statusCode, int durationMs, String error) {

    public boolean succeeded() {
        return statusCode != null && statusCode >= 200 && statusCode < 300;
    }
}