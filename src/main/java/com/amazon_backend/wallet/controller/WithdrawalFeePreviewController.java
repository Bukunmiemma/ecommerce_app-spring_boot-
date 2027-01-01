package com.amazon_backend.wallet.controller;
import com.amazon_backend.wallet.dto.WithdrawalFeePreviewResponse;
import com.amazon_backend.wallet.service.PaystackTransferFeeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/withdrawals")
public class WithdrawalFeePreviewController {

    private final PaystackTransferFeeService feeService;

    public WithdrawalFeePreviewController(
            PaystackTransferFeeService feeService
    ) {
        this.feeService = feeService;
    }

    @GetMapping("/fee-preview")
    public ResponseEntity<WithdrawalFeePreviewResponse> preview(
            @RequestParam BigDecimal amount
    ) {

        var calculation = feeService.calculate(amount);

        return ResponseEntity.ok(
                new WithdrawalFeePreviewResponse(
                        calculation.getRequestedAmount(),
                        calculation.getTransferAmount(),
                        calculation.getTransferFee(),
                        calculation.getStampDuty(),
                        calculation.getTotalCharges(),
                        calculation.getTotalWalletDebit(),
                        calculation.getRemainingAmount(),
                        "NGN"
                )
        );
    }
}