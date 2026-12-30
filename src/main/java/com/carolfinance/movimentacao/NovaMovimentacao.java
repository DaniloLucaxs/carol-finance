package com.carolfinance.movimentacao;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record NovaMovimentacao(
        @NotBlank @Size(max = 120) String descricao,
        @NotNull Tipo tipo,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal valor,
        @NotBlank @Size(max = 60) String categoria,
        @NotNull LocalDate data,
        Pagamento pagamento,
        Prioridade prioridade
) {
    public NovaMovimentacao {
        if (pagamento == null) pagamento = Pagamento.NAO_INFORMADO;
        if (prioridade == null) prioridade = Prioridade.REVISAR;
    }
    public NovaMovimentacao(String descricao, Tipo tipo, BigDecimal valor, String categoria, LocalDate data) {
        this(descricao,tipo,valor,categoria,data,null,null);
    }
}
