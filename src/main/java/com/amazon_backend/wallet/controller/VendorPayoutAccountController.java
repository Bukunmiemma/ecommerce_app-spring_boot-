package com.amazon_backend.wallet.controller;
import com.amazon_backend.wallet.dto.*;
import com.amazon_backend.wallet.service.VendorPayoutAccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/stores/{storeId}")
public class VendorPayoutAccountController {

    private final VendorPayoutAccountService payoutAccountService;

    public VendorPayoutAccountController(
            VendorPayoutAccountService payoutAccountService
    ) {
        this.payoutAccountService = payoutAccountService;
    }

    // Get list of Nigerian banks
    @GetMapping("/payout/banks")
    public ResponseEntity<List<PayoutBankResponse>> getBanks(
            @PathVariable Long storeId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {

        return ResponseEntity.ok(
                payoutAccountService.getBanks(
                        storeId,
                        userDetails.getUsername()
                )
        );
    }
    //Verify bank account
    @PostMapping("/payout-account/verify")
    public ResponseEntity<PayoutAccountVerificationResponse>
    verifyAccount(
            @PathVariable Long storeId,
            @Valid @RequestBody VerifyPayoutAccountRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {

        return ResponseEntity.ok(
                payoutAccountService.verifyAccount(
                        storeId,
                        userDetails.getUsername(),
                        request
                )
        );
    }

      // Save payout account
    @PostMapping("/payout-account")
    public ResponseEntity<PayoutAccountResponse> savePayoutAccount(
            @PathVariable Long storeId,
            @Valid @RequestBody SavePayoutAccountRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        payoutAccountService.savePayoutAccount(
                                storeId,
                                userDetails.getUsername(),
                                request
                        )
                );
    }

    @GetMapping("/payout-account")
    public ResponseEntity<PayoutAccountResponse> getPayoutAccount(
            @PathVariable Long storeId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {

        return ResponseEntity.ok(
                payoutAccountService.getPayoutAccount(
                        storeId,
                        userDetails.getUsername()
                )
        );
    }
}
