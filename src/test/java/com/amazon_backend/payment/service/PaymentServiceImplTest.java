package com.amazon_backend.payment.service;
import com.sun.net.httpserver.HttpServer;
import org.junit.Test;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import java.net.InetSocketAddress;
import static org.junit.Assert.assertThrows;

 public class PaymentServiceImplTest {

    @Test
   public  void temporaryPaystackFailureMustNotFailOrConfirmPayment()
            throws Exception {

        String reference = "TEST-PAYSTACK-503";

        HttpServer mockPaystack = HttpServer.create(
                new InetSocketAddress("localhost", 0), 0
        );

        mockPaystack.createContext(
                "/transaction/verify/" + reference,
                exchange -> {
                    exchange.sendResponseHeaders(503, -1);
                    exchange.close();
                }
        );

        mockPaystack.start();

        try {
            String mockBaseUrl =
                    "http://localhost:" +
                            mockPaystack.getAddress().getPort();

            RestClient restClient = RestClient.builder()
                    .baseUrl(mockBaseUrl)
                    .build();

            PaymentServiceImpl paymentService =
                    new PaymentServiceImpl(
                            null,
                            restClient
                    );

            assertThrows(
                    HttpServerErrorException.class,
                    () -> paymentService.verifyPaymentForExpiration(reference)
            );

        } finally {
            mockPaystack.stop(0);
        }
    }
}