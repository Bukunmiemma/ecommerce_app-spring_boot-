package com.amazon_backend.wallet.dto;
import java.util.List;



public class VendorWalletTransactionPageResponse {

    private List<VendorLedgerEntryResponse> transactions;

    private int currentPage;

    private int pageSize;

    private long totalElements;

    private int totalPages;

    private boolean first;

    private boolean last;

    public VendorWalletTransactionPageResponse(
            List<VendorLedgerEntryResponse> transactions,
            int currentPage,
            int pageSize,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last
    ) {
        this.transactions = transactions;
        this.currentPage = currentPage;
        this.pageSize = pageSize;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
        this.first = first;
        this.last = last;
    }

    public List<VendorLedgerEntryResponse> getTransactions() {
        return transactions;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getPageSize() {
        return pageSize;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public boolean isFirst() {
        return first;
    }

    public boolean isLast() {
        return last;
    }
}