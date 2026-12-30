package com.amazon_backend.wallet.controller;
import com.amazon_backend.wallet.dto.AdminWithdrawalPayoutRequest;
import com.amazon_backend.wallet.dto.AdminWithdrawalResponse;
import com.amazon_backend.wallet.dto.AdminWithdrawalReviewRequest;
import com.amazon_backend.wallet.service.AdminWithdrawalService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;


@RestController
@RequestMapping("/api/admin/withdrawals")
@PreAuthorize("hasRole('ADMIN')")
public class AdminWithdrawalController {

    private final AdminWithdrawalService withdrawalService;

    public AdminWithdrawalController(
            AdminWithdrawalService withdrawalService
    ) {
        this.withdrawalService = withdrawalService;
    }

    /*
     * Retrieve pending withdrawal requests.
     */
    @GetMapping("/pending")
    public ResponseEntity<List<AdminWithdrawalResponse>>
    getPendingWithdrawals() {

        return ResponseEntity.ok(
                withdrawalService.getPendingWithdrawals()
        );
    }

    /*
     * Retrieve all withdrawal requests.
     */
    @GetMapping
    public ResponseEntity<List<AdminWithdrawalResponse>>
    getAllWithdrawals() {

        return ResponseEntity.ok(
                withdrawalService.getAllWithdrawals()
        );
    }

    /*
     * Approve withdrawal request.
     */
    @PatchMapping("/{withdrawalId}/approve")
    public ResponseEntity<AdminWithdrawalResponse>
    approveWithdrawal(

            @PathVariable Long withdrawalId,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                withdrawalService.approveWithdrawal(
                        withdrawalId,
                        userDetails.getUsername()
                )
        );
    }

    /*
     * Reject withdrawal request.
     */
    @PatchMapping("/{withdrawalId}/reject")
    public ResponseEntity<AdminWithdrawalResponse>
    rejectWithdrawal(

            @PathVariable Long withdrawalId,

            @Valid @RequestBody AdminWithdrawalReviewRequest request,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                withdrawalService.rejectWithdrawal(
                        withdrawalId,
                        userDetails.getUsername(),
                        request
                )
        );
    }

    /*
     * Confirm successful bank payout.
     */
    @PatchMapping("/{withdrawalId}/paid")
    public ResponseEntity<AdminWithdrawalResponse>
    markWithdrawalAsPaid(

            @PathVariable Long withdrawalId,

            @Valid @RequestBody AdminWithdrawalPayoutRequest request,

            @AuthenticationPrincipal UserDetails userDetails

    ) {

        return ResponseEntity.ok(
                withdrawalService.markWithdrawalAsPaid(
                        withdrawalId,
                        userDetails.getUsername(),
                        request
                )
        );
    }
}
