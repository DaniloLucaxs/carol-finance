package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
class Relatorios {
    record Relatorio(LocalDate inicio, LocalDate fim, BigDecimal receitas, BigDecimal despesas,
                     BigDecimal saldo, BigDecimal despesasAnteriores, MovimentacaoResposta maior,
                     Map<String,BigDecimal> categorias, Map<Pagamento,BigDecimal> pagamentos,
                     Map<Prioridade,BigDecimal> prioridades) {}

    private final MovimentacaoService movimentos;

    Relatorios(MovimentacaoService movimentos) { this.movimentos = movimentos; }

    public Relatorio gerar(String usuario, LocalDate fim, String janela, String busca) {
        var inicio = switch (janela) {
            case "dia" -> fim;
            case "semana" -> fim.minusDays(6);
            case "mes" -> fim.withDayOfMonth(1);
            default -> throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        };
        var anterior = switch (janela) {
            case "dia" -> inicio.minusDays(1);
            case "semana" -> inicio.minusWeeks(1);
            default -> inicio.minusMonths(1);
        };
        var fimAnterior = janela.equals("mes") ? fim.minusMonths(1) : inicio.minusDays(1);
        var categorias = new TreeMap<String,BigDecimal>(String.CASE_INSENSITIVE_ORDER);
        var pagamentos = new EnumMap<Pagamento,BigDecimal>(Pagamento.class);
        var prioridades = new EnumMap<Prioridade,BigDecimal>(Prioridade.class);
        var despesas = BigDecimal.ZERO.setScale(2);
        var receitas = despesas;
        var anteriores = despesas;
        MovimentacaoResposta maior = null;
        var termo = busca.strip().toLowerCase(Locale.ROOT);
        for (var m : movimentos.listar(usuario,new Filtro(anterior,fim,null))) {
            if (!m.descricao().toLowerCase(Locale.ROOT).contains(termo)
                    && !m.categoria().toLowerCase(Locale.ROOT).contains(termo)) continue;
            if (m.data().isBefore(inicio)) {
                if (!m.data().isAfter(fimAnterior) && m.tipo()==Tipo.DESPESA)
                    anteriores = anteriores.add(m.valor());
            } else if (m.tipo()==Tipo.RECEITA) {
                receitas = receitas.add(m.valor());
            } else {
                despesas = despesas.add(m.valor());
                categorias.merge(m.categoria(),m.valor(),BigDecimal::add);
                pagamentos.merge(m.pagamento(),m.valor(),BigDecimal::add);
                prioridades.merge(m.prioridade(),m.valor(),BigDecimal::add);
                if (maior==null || maior.valor().compareTo(m.valor())<0) maior=m;
            }
        }
        return new Relatorio(inicio,fim,receitas,despesas,receitas.subtract(despesas),anteriores,
                maior,categorias,pagamentos,prioridades);
    }
}
