package com.carolfinance.movimentacao;

import java.time.LocalDate;

record Filtro(LocalDate inicio, LocalDate fim, String categoria) {
    Filtro {
        if (categoria != null) {
            categoria = categoria.strip();
            if (categoria.isEmpty()) categoria = null;
        }
    }
}
