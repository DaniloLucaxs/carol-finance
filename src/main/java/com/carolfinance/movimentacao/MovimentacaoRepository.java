package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long> {
    List<Movimentacao> findAllByOrderByDataDescIdDesc();

    interface Lancamento {
        Tipo getTipo();
        BigDecimal getValor();
    }

    List<Lancamento> findAllProjectedBy();
}
