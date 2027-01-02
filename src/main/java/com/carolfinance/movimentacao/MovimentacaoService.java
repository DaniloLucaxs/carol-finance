package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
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
    public MovimentacaoResposta registrar(String usuario, NovaMovimentacao entrada) {
        return repository.save(new Movimentacao(usuario, entrada)).resposta();
    }

    @Transactional(readOnly = true)
    public List<MovimentacaoResposta> listar(String usuario, Filtro filtro) {
        return filtrar(usuario, filtro).stream()
                .map(Movimentacao::resposta).toList();
    }

    @Transactional(readOnly = true)
    public ResumoFinanceiro resumir(String usuario, Filtro filtro) {
        var lancamentos = filtrar(usuario, filtro);
        BigDecimal receitas = BigDecimal.ZERO.setScale(2);
        BigDecimal despesas = BigDecimal.ZERO.setScale(2);

        for (var lancamento : lancamentos) {
            switch (lancamento.tipo()) {
                case RECEITA -> receitas = receitas.add(lancamento.valor());
                case DESPESA -> despesas = despesas.add(lancamento.valor());
            }
        }
        return new ResumoFinanceiro(receitas, despesas, receitas.subtract(despesas), lancamentos.size());
    }

    private List<Movimentacao> filtrar(String usuario, Filtro filtro) {
        if (filtro.inicio() != null && filtro.fim() != null && filtro.inicio().isAfter(filtro.fim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return repository.filtrar(usuario, filtro.inicio(), filtro.fim(), filtro.categoria());
    }

    private Movimentacao buscar(String usuario, long id) {
        return repository.findByIdAndUsuario(id, usuario)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public MovimentacaoResposta consultar(String usuario, long id) {
        return buscar(usuario, id).resposta();
    }

    @Transactional
    public MovimentacaoResposta editar(String usuario, long id, NovaMovimentacao entrada) {
        var registro = buscar(usuario, id);
        registro.atualizar(entrada);
        return registro.resposta();
    }

    @Transactional
    public void excluir(String usuario, long id) {
        repository.delete(buscar(usuario, id));
    }
}
