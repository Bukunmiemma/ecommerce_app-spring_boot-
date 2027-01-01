package com.amazon_backend.wallet.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class PaystackTransferFeeService {

    private final BigDecimal lowTransferLimit;
    private final BigDecimal highTransferLimit;
    private final BigDecimal lowTransferFee;
    private final BigDecimal mediumTransferFee;
    private final BigDecimal highTransferFee;
    private final BigDecimal stampDuty;
    private final BigDecimal stampDutyThreshold;

    public PaystackTransferFeeService(
            @Value("${paystack.transfer-fees.low-limit:5000}")
            BigDecimal lowTransferLimit,

            @Value("${paystack.transfer-fees.high-limit:50000}")
            BigDecimal highTransferLimit,

            @Value("${paystack.transfer-fees.low:10}")
            BigDecimal lowTransferFee,

            @Value("${paystack.transfer-fees.medium:25}")
            BigDecimal mediumTransferFee,

            @Value("${paystack.transfer-fees.high:50}")
            BigDecimal highTransferFee,

            @Value("${paystack.transfer-fees.stamp-duty:50}")
            BigDecimal stampDuty,

            @Value("${paystack.transfer-fees.stamp-threshold:10000}")
            BigDecimal stampDutyThreshold
    ) {
        this.lowTransferLimit = lowTransferLimit;
        this.highTransferLimit = highTransferLimit;
        this.lowTransferFee = lowTransferFee;
        this.mediumTransferFee = mediumTransferFee;
        this.highTransferFee = highTransferFee;
        this.stampDuty = stampDuty;
        this.stampDutyThreshold = stampDutyThreshold;
    }

    public FeeCalculation calculate(BigDecimal withdrawalBudget) {

        if (withdrawalBudget == null
                || withdrawalBudget.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Withdrawal amount must be greater than zero"
            );
        }

        withdrawalBudget = withdrawalBudget.setScale(
                2,
                RoundingMode.UNNECESSARY
        );

        List<FeeCalculation> candidates = new ArrayList<>();

        addCandidate(
                candidates,
                withdrawalBudget,
                BigDecimal.ZERO,
                lowTransferLimit,
                lowTransferFee,
                false
        );

        addCandidate(
                candidates,
                withdrawalBudget,
                lowTransferLimit.add(new BigDecimal("0.01")),
                stampDutyThreshold.subtract(new BigDecimal("0.01")),
                mediumTransferFee,
                false
        );

        addCandidate(
                candidates,
                withdrawalBudget,
                stampDutyThreshold,
                highTransferLimit,
                mediumTransferFee,
                true
        );

        addCandidate(
                candidates,
                withdrawalBudget,
                highTransferLimit.add(new BigDecimal("0.01")),
                withdrawalBudget,
                highTransferFee,
                true
        );

        return candidates.stream()
                .max((a, b) ->
                        a.getTransferAmount()
                                .compareTo(b.getTransferAmount())
                )
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Withdrawal amount is too small to cover Paystack charges"
                        )
                );
    }

    private void addCandidate(
            List<FeeCalculation> candidates,
            BigDecimal budget,
            BigDecimal minimum,
            BigDecimal maximum,
            BigDecimal transferFee,
            boolean stampDutyApplicable
    ) {

        BigDecimal duty = stampDutyApplicable
                ? stampDuty
                : BigDecimal.ZERO;

        BigDecimal possibleTransfer = budget
                .subtract(transferFee)
                .subtract(duty);

        BigDecimal transferAmount = possibleTransfer.min(maximum)
                .setScale(2, RoundingMode.DOWN);

        if (transferAmount.compareTo(minimum) < 0) {
            return;
        }

        BigDecimal totalCharges = transferFee.add(duty);

        BigDecimal totalDebit = transferAmount.add(totalCharges);

        if (totalDebit.compareTo(budget) > 0) {
            return;
        }

        BigDecimal remainder = budget.subtract(totalDebit);

        candidates.add(new FeeCalculation(
                budget,
                transferAmount,
                transferFee,
                duty,
                totalCharges,
                totalDebit,
                remainder
        ));
    }

    public static class FeeCalculation {

        private final BigDecimal requestedAmount;
        private final BigDecimal transferAmount;
        private final BigDecimal transferFee;
        private final BigDecimal stampDuty;
        private final BigDecimal totalCharges;
        private final BigDecimal totalWalletDebit;
        private final BigDecimal remainingAmount;

        public FeeCalculation(
                BigDecimal requestedAmount,
                BigDecimal transferAmount,
                BigDecimal transferFee,
                BigDecimal stampDuty,
                BigDecimal totalCharges,
                BigDecimal totalWalletDebit,
                BigDecimal remainingAmount
        ) {
            this.requestedAmount = requestedAmount;
            this.transferAmount = transferAmount;
            this.transferFee = transferFee;
            this.stampDuty = stampDuty;
            this.totalCharges = totalCharges;
            this.totalWalletDebit = totalWalletDebit;
            this.remainingAmount = remainingAmount;
        }

        public BigDecimal getRequestedAmount() {
            return requestedAmount;
        }

        public BigDecimal getTransferAmount() {
            return transferAmount;
        }

        public BigDecimal getTransferFee() {
            return transferFee;
        }

        public BigDecimal getStampDuty() {
            return stampDuty;
        }

        public BigDecimal getTotalCharges() {
            return totalCharges;
        }

        public BigDecimal getTotalWalletDebit() {
            return totalWalletDebit;
        }

        public BigDecimal getRemainingAmount() {
            return remainingAmount;
        }
    }
}