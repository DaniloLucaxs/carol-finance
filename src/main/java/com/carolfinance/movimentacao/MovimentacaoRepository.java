package com.carolfinance.movimentacao;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long> {
    List<Movimentacao> findAllByOrderByDataDescIdDesc();
}
