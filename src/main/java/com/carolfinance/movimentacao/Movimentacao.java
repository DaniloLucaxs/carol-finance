package com.carolfinance.movimentacao;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "movimentacoes")
class Movimentacao {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String descricao;
    @Enumerated(EnumType.STRING)
    private Tipo tipo;
    @Column(precision = 15, scale = 2)
    private BigDecimal valor;
    private String categoria;
    private LocalDate data;

    protected Movimentacao() {}

    @Column(nullable = false, updatable = false)
    private String usuario;

    Movimentacao(String usuario, NovaMovimentacao entrada) {
        this.usuario = usuario;
        atualizar(entrada);
    }

    void atualizar(NovaMovimentacao entrada) {
        descricao = entrada.descricao().strip();
        tipo = entrada.tipo();
        valor = entrada.valor().setScale(2);
        categoria = entrada.categoria().strip();
        data = entrada.data();
    }

    Tipo tipo() { return tipo; }
    BigDecimal valor() { return valor; }

    MovimentacaoResposta resposta() {
        return new MovimentacaoResposta(id, descricao, tipo, valor, categoria, data);
    }
}
