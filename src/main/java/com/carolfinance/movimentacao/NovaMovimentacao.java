package com.carolfinance.movimentacao;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record NovaMovimentacao(
        @NotBlank @Size(max = 120) String descricao,
        @NotNull Tipo tipo,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal valor,
        @NotBlank @Size(max = 60) String categoria,
        @NotNull LocalDate data
) {}
