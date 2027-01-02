package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

record Proposta(List<NovaMovimentacao> itens, BigDecimal valor, String nome, LocalDate data, UUID meta, Agenda.Acao acao) {
    Proposta(List<NovaMovimentacao> itens, BigDecimal valor, String nome, LocalDate data, UUID meta) {
        this(itens,valor,nome,data,meta,null);
    }
    static Proposta lote(List<NovaMovimentacao> itens) {
        return new Proposta(itens, null, null, null, null);
    }
}
