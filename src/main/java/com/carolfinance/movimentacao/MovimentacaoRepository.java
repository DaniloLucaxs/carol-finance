package com.carolfinance.movimentacao;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface MovimentacaoRepository extends Repository<Movimentacao, Long> {
    Movimentacao save(Movimentacao movimentacao);
    void delete(Movimentacao movimentacao);
    Optional<Movimentacao> findByIdAndUsuario(Long id, String usuario);

    @Query("""
            select m from Movimentacao m where m.usuario = :usuario
            and m.data between coalesce(:inicio, m.data) and coalesce(:fim, m.data)
            and (:categoria is null or lower(m.categoria) = lower(:categoria))
            order by m.data desc, m.id desc
            """)
    List<Movimentacao> filtrar(String usuario, LocalDate inicio, LocalDate fim, String categoria);
}
