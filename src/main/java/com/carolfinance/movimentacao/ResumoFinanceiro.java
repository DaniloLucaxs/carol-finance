package com.carolfinance.movimentacao;

import java.math.BigDecimal;

public record ResumoFinanceiro(
        BigDecimal totalReceitas,
        BigDecimal totalDespesas,
        BigDecimal saldo,
        long quantidadeMovimentacoes
) {}
