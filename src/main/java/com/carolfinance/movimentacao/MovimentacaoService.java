package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MovimentacaoService {
    private final MovimentacaoRepository repository;

    MovimentacaoService(MovimentacaoRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public MovimentacaoResposta registrar(NovaMovimentacao entrada) {
        return repository.save(new Movimentacao(entrada)).resposta();
    }

    @Transactional(readOnly = true)
    public List<MovimentacaoResposta> listar() {
        return repository.findAllByOrderByDataDescIdDesc().stream()
                .map(Movimentacao::resposta).toList();
    }

    @Transactional(readOnly = true)
    public ResumoFinanceiro resumir() {
        var lancamentos = repository.findAllProjectedBy();
        BigDecimal receitas = BigDecimal.ZERO.setScale(2);
        BigDecimal despesas = BigDecimal.ZERO.setScale(2);

        for (var lancamento : lancamentos) {
            switch (lancamento.getTipo()) {
                case RECEITA -> receitas = receitas.add(lancamento.getValor());
                case DESPESA -> despesas = despesas.add(lancamento.getValor());
            }
        }
        return new ResumoFinanceiro(receitas, despesas, receitas.subtract(despesas), lancamentos.size());
    }
}
