package com.amazon_backend.wallet.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class PaystackPayoutService {

    private final RestClient paystackRestClient;

    public PaystackPayoutService(RestClient paystackRestClient) {
        this.paystackRestClient = paystackRestClient;
    }

    public List<BankData> getNigerianBanks() {

        try {
            BankListResponse response = paystackRestClient
                    .get()
                    .uri("/bank?currency=NGN&perPage=100")
                    .retrieve()
                    .body(BankListResponse.class);

            if (response == null || !response.status
                    || response.data == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Unable to retrieve banks from Paystack"
                );
            }

            return response.data;

        } catch (RestClientResponseException ex) {
            throw handlePaystackError(ex);
        }
    }

    public BankData getBankByCode(String bankCode) {

        return getNigerianBanks()
                .stream()
                .filter(bank -> bankCode.equals(bank.code))
                .findFirst()
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Selected bank is not supported"
                        )
                );
    }

    public String resolveAccount(
            String accountNumber,
            String bankCode
    ) {

        try {
            ResolveResponse response = paystackRestClient
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/bank/resolve")
                            .queryParam("account_number", accountNumber)
                            .queryParam("bank_code", bankCode)
                            .build())
                    .retrieve()
                    .body(ResolveResponse.class);

            if (response == null || !response.status
                    || response.data == null
                    || response.data.account_name == null
                    || response.data.account_name.isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Unable to verify this bank account"
                );
            }

            return response.data.account_name.trim();

        } catch (RestClientResponseException ex) {
            throw handlePaystackError(ex);
        }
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

        try {
            RecipientResponse response = paystackRestClient
                    .post()
                    .uri("/transferrecipient")
                    .body(request)
                    .retrieve()
                    .body(RecipientResponse.class);

            if (response == null || !response.status
                    || response.data == null
                    || response.data.recipient_code == null
                    || response.data.recipient_code.isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Invalid recipient response from Paystack"
                );
            }

            return response.data.recipient_code;

        } catch (RestClientResponseException ex) {
            throw handlePaystackError(ex);
        }
    }

    private ResponseStatusException handlePaystackError(
            RestClientResponseException ex
    ) {

        if (ex.getStatusCode().value() == 429) {
            return new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Paystack's test-mode account verification limit " +
                            "has been reached. Please retry when the limit resets."
            );
        }

        return new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Paystack could not complete the requested operation."
        );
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
        public String account_number;
        public String account_name;
    }

    public static class RecipientResponse {
        public boolean status;
        public RecipientData data;
    }

    public static class RecipientData {
        public String recipient_code;
    }
}