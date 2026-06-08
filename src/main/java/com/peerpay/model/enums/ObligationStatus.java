package com.peerpay.model.enums;

public enum ObligationStatus {
    PENDING,    // awaiting accept
    ACTIVE,     // accepted and outstanding
    PAID,       // completed
    OVERDUE,    // past due date
    DECLINED    // rejected
}
