package com.example.graph.web.dto;

import java.math.BigDecimal;

/**
 * Amount totals for one currency.
 * credit = sum of CREDIT amounts, debit = sum of DEBIT amounts,
 * net = credit - debit, gross = credit + debit (total money moved).
 */
public record AmountTotals(BigDecimal credit, BigDecimal debit, BigDecimal net, BigDecimal gross) {

    public static final AmountTotals ZERO =
            new AmountTotals(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public AmountTotals add(String direction, BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount.abs();
        if ("DEBIT".equalsIgnoreCase(direction)) {
            return new AmountTotals(credit, debit.add(value), net.subtract(value), gross.add(value));
        }
        // CREDIT (and any unknown direction) counts as money in.
        return new AmountTotals(credit.add(value), debit, net.add(value), gross.add(value));
    }
}
