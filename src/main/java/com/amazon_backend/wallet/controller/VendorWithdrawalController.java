package com.amazon_backend.wallet.controller;
import com.amazon_backend.wallet.dto.WithdrawalRequest;
import com.amazon_backend.wallet.dto.WithdrawalResponse;
import com.amazon_backend.wallet.service.VendorWithdrawalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/stores/{storeId}/withdrawals")
public class VendorWithdrawalController {

    private final VendorWithdrawalService withdrawalService;

    public VendorWithdrawalController(
            VendorWithdrawalService withdrawalService
    ) {
        this.withdrawalService = withdrawalService;
    }

    /*
     * Vendor requests withdrawal.
     */
    @PostMapping
    public ResponseEntity<WithdrawalResponse> requestWithdrawal(

            @PathVariable Long storeId,

            @Valid @RequestBody WithdrawalRequest request,

            @RequestHeader("Idempotency-Key") String idempotencyKey,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        WithdrawalResponse response =
                withdrawalService.requestWithdrawal(
                        storeId,
                        userDetails.getUsername(),
                        request,
                        idempotencyKey
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    /*
     * Vendor retrieves withdrawal history.
     */
    @GetMapping
    public ResponseEntity<List<WithdrawalResponse>> getHistory(

            @PathVariable Long storeId,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                withdrawalService.getWithdrawalHistory(
                        storeId,
                        userDetails.getUsername()
                )
        );
    }
}