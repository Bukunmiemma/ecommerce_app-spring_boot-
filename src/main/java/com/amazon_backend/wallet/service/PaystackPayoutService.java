package com.amazon_backend.wallet.service;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Service
public class PaystackPayoutService {

    private final RestClient paystackRestClient;

    public PaystackPayoutService(RestClient paystackRestClient) {
        this.paystackRestClient = paystackRestClient;
    }

    public List<BankData> getNigerianBanks() {

        BankListResponse response = paystackRestClient
                .get()
                .uri("/bank?currency=NGN&perPage=100")
                .retrieve()
                .body(BankListResponse.class);

        if (response == null
                || !response.status
                || response.data == null) {

            throw new IllegalStateException(
                    "Unable to retrieve banks from Paystack"
            );
        }

        return response.data;
    }

    public BankData getBankByCode(String bankCode) {

        return getNigerianBanks()
                .stream()
                .filter(bank -> bankCode.equals(bank.code))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Selected bank is not supported"
                        )
                );
    }

    public String resolveAccount(
            String accountNumber,
            String bankCode
    ) {

        ResolveResponse response = paystackRestClient
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/bank/resolve")
                        .queryParam("account_number", accountNumber)
                        .queryParam("bank_code", bankCode)
                        .build())
                .retrieve()
                .body(ResolveResponse.class);

        if (response == null
                || !response.status
                || response.data == null
                || response.data.accountName == null
                || response.data.accountName.isBlank()) {

            throw new IllegalArgumentException(
                    "Unable to verify this bank account"
            );
        }

        return response.data.accountName.trim();
    }

    public String createTransferRecipient(
            String accountName,
            String accountNumber,
            String bankCode
    ) {

        Map<String, Object> request = Map.of(
                "type", "nuban",
                "name", accountName,
                "account_number", accountNumber,
                "bank_code", bankCode,
                "currency", "NGN"
        );

        RecipientResponse response;

        try {
            response = paystackRestClient
                    .post()
                    .uri("/transferrecipient")
                    .body(request)
                    .retrieve()
                    .body(RecipientResponse.class);

        } catch (RestClientResponseException ex) {

            throw new IllegalStateException(
                    "Paystack could not create the payout recipient"
            );
        }

        if (response == null
                || !response.status
                || response.data == null
                || response.data.recipientCode == null
                || response.data.recipientCode.isBlank()) {

            throw new IllegalStateException(
                    "Invalid recipient response from Paystack"
            );
        }

        return response.data.recipientCode;
    }

    public static class BankListResponse {
        public boolean status;
        public List<BankData> data;
    }

    public static class BankData {
        public String name;
        public String code;
    }

    public static class ResolveResponse {
        public boolean status;
        public ResolveData data;
    }

    public static class ResolveData {
        public String accountNumber;
        public String accountName;
    }

    public static class RecipientResponse {
        public boolean status;
        public RecipientData data;
    }

    public static class RecipientData {
        public String recipientCode;
    }
}