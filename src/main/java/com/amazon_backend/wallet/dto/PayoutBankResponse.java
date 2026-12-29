package com.amazon_backend.wallet.dto;

public class PayoutBankResponse {

    private String name;
    private String code;

    public PayoutBankResponse() {
    }

    public PayoutBankResponse(String name, String code) {
        this.name = name;
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public String getCode() {
        return code;
    }
}
