package com.carolfinance.movimentacao;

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
}
