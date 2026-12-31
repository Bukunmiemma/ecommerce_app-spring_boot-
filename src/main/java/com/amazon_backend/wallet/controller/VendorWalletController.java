package com.amazon_backend.wallet.controller;
import com.amazon_backend.wallet.dto.VendorWalletSummaryResponse;
import com.amazon_backend.wallet.dto.VendorWalletTransactionPageResponse;
import com.amazon_backend.wallet.service.VendorWalletQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/stores/{storeId}/wallet")
public class VendorWalletController {

    private final VendorWalletQueryService walletQueryService;

    public VendorWalletController(
            VendorWalletQueryService walletQueryService
    ) {
        this.walletQueryService = walletQueryService;
    }

    /*
     * Retrieve vendor financial dashboard summary.
     */
    @GetMapping("/summary")
    public ResponseEntity<VendorWalletSummaryResponse> getSummary(

            @PathVariable Long storeId,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                walletQueryService.getWalletSummary(
                        storeId,
                        userDetails.getUsername()
                )
        );
    }

    /*
     * Retrieve paginated financial transaction history.
     */
    @GetMapping("/transactions")
    public ResponseEntity<VendorWalletTransactionPageResponse>
    getTransactions(

            @PathVariable Long storeId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                walletQueryService.getTransactions(
                        storeId,
                        userDetails.getUsername(),
                        page,
                        size
                )
        );
    }
}