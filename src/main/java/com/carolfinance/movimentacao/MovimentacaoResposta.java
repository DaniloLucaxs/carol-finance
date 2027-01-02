package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MovimentacaoResposta(Long id, String descricao, Tipo tipo, BigDecimal valor,
                                   String categoria, LocalDate data, Pagamento pagamento, Prioridade prioridade) {}
