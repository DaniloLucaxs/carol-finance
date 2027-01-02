package com.carolfinance.movimentacao;

import com.carolfinance.movimentacao.PlanejamentoController.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class PlanejamentoService {
    private final JdbcTemplate jdbc;
    private final MovimentacaoService movimentos;
    private final Clock clock;

    PlanejamentoService(JdbcTemplate jdbc, MovimentacaoService movimentos, Clock clock) {
        this.jdbc = jdbc;
        this.movimentos = movimentos;
        this.clock = clock;
    }

    @Transactional
    public Orcamento definir(String usuario, YearMonth mes, BigDecimal limite) {
        jdbc.queryForObject("select login from usuarios where login=? for update", String.class, usuario);
        var data = mes.atDay(1);
        if (jdbc.update("update orcamentos set limite=? where usuario=? and mes=?", limite, usuario, data) == 0) {
            jdbc.update("insert into orcamentos(usuario, mes, limite) values (?,?,?)", usuario, data, limite);
        }
        return orcamento(usuario, mes);
    }

    public Orcamento orcamento(String usuario, YearMonth mes) {
        var limite = jdbc.queryForList("select limite from orcamentos where usuario=? and mes=?",
                BigDecimal.class, usuario, mes.atDay(1)).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orçamento não definido"));
        var despesas = movimentos.resumir(usuario, periodo(mes)).totalDespesas();
        var disponivel = limite.subtract(despesas);
        LocalDate hoje = LocalDate.now(clock);
        var inicio = hoje.isAfter(mes.atDay(1)) ? hoje : mes.atDay(1);
        int dias = Math.max(0, (int) ChronoUnit.DAYS.between(inicio, mes.atEndOfMonth()) + 1);
        var media = dias == 0 ? BigDecimal.ZERO.setScale(2)
                : disponivel.max(BigDecimal.ZERO).divide(BigDecimal.valueOf(dias), 2, RoundingMode.DOWN);
        return new Orcamento(mes, limite, despesas, disponivel, dias, media);
    }

    private Filtro periodo(YearMonth mes) {
        return new Filtro(mes.atDay(1), mes.atEndOfMonth(), null);
    }

    public Map<String, BigDecimal> categorias(String usuario, YearMonth mes) {
        var totais = new TreeMap<String, BigDecimal>(String.CASE_INSENSITIVE_ORDER);
        for (var item : movimentos.listar(usuario, periodo(mes))) {
            if (item.tipo() == Tipo.DESPESA) totais.merge(item.categoria(), item.valor(), BigDecimal::add);
        }
        return totais;
    }

    public Simulacao simular(String usuario, YearMonth mes, BigDecimal compra) {
        var antes = orcamento(usuario, mes).disponivel();
        var depois = antes.subtract(compra);
        return new Simulacao(antes, compra, depois, depois.signum() >= 0);
    }

    @Transactional
    public Meta criar(String usuario, NovaMeta entrada) {
        if (entrada.prazo().isBefore(LocalDate.now(clock))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var id = UUID.randomUUID();
        jdbc.update("insert into metas(id, usuario, nome, alvo, prazo) values (?,?,?,?,?)",
                id, usuario, entrada.nome().strip(), entrada.alvo(), entrada.prazo());
        return meta(usuario, id);
    }

    public List<Meta> metas(String usuario) {
        return consultar(usuario, null);
    }

    public Meta meta(String usuario, UUID id) {
        return consultar(usuario, id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private List<Meta> consultar(String usuario, UUID id) {
        String sql = """
                select m.id, m.nome, m.alvo, m.prazo, coalesce(sum(c.valor),0) acumulado
                from metas m left join contribuicoes c on c.meta=m.id
                where (m.usuario=? or m.parceiro=?)
                """ + (id == null ? "" : " and m.id=? ") + """
                group by m.id, m.nome, m.alvo, m.prazo order by m.prazo, m.id
                """;
        return jdbc.query(sql, (rs, n) -> {
            var prazo = rs.getObject("prazo", LocalDate.class);
            var alvo = rs.getBigDecimal("alvo");
            var acumulado = rs.getBigDecimal("acumulado").setScale(2);
            var restante = alvo.subtract(acumulado);
            var percentual = acumulado.movePointRight(2).divide(alvo, 2, RoundingMode.DOWN);
            var hoje = LocalDate.now(clock);
            long meses = ChronoUnit.MONTHS.between(YearMonth.from(hoje), YearMonth.from(prazo)) + 1;
            boolean vencida = prazo.isBefore(hoje);
            boolean atingida = restante.signum() == 0;
            var mensal = vencida && !atingida ? null
                    : restante.divide(BigDecimal.valueOf(Math.max(1, meses)), 2, RoundingMode.UP);
            return new Meta(rs.getObject("id", UUID.class), rs.getString("nome"), alvo, prazo,
                    acumulado, restante, percentual, mensal, atingida ? "ATINGIDA" : vencida ? "VENCIDA" : "ATIVA");
        }, id == null ? new Object[]{usuario,usuario} : new Object[]{usuario,usuario,id});
    }

    @Transactional
    public Meta contribuir(String usuario, UUID id, UUID chave, BigDecimal valor) {
        if (jdbc.queryForList("select id from metas where (usuario=? or parceiro=?) and id=? for update", usuario, usuario, id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var atual = meta(usuario, id);
        var anterior = jdbc.queryForList("select valor from contribuicoes where meta=? and chave=? and autor=?",
                BigDecimal.class, id, chave, usuario);
        if (!anterior.isEmpty() && anterior.getFirst().compareTo(valor) == 0) return atual;
        if (!jdbc.queryForList("select chave from contribuicoes where meta=? and chave=?",id,chave).isEmpty() || valor.compareTo(atual.restante()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        jdbc.update("insert into contribuicoes(meta, chave, valor, autor) values (?,?,?,?)", id, chave, valor, usuario);
        return meta(usuario, id);
    }

    @Transactional
    public String convite(String usuario, String destinatario, String nome) {
        var lista = metas(usuario).stream().filter(m -> m.nome().equalsIgnoreCase(nome)).toList();
        if (lista.size()!=1 || usuario.equals(destinatario) ||
                jdbc.queryForList("select login from usuarios where login=?", destinatario).isEmpty())
            return "Confira a conta e o nome único da meta.";
        var id = lista.getFirst().id();
        if (jdbc.update("""
                update metas set convidado=?, validade=?
                where id=? and usuario=? and parceiro is null
                """, destinatario, OffsetDateTime.now(clock).plusHours(24), id, usuario)!=1)
            return "Só o titular de uma meta individual pode convidar.";
        return "Envie à pessoa este comando, válido por 24 horas. Ela poderá ver e contribuir apenas nesta meta.\n/aceitar " + id;
    }

    @Transactional
    public String aceitar(String usuario, UUID id) {
        int n = jdbc.update("""
                update metas set parceiro=?, convidado=null, validade=null
                where id=? and convidado=? and validade>? and parceiro is null
                """, usuario, id, usuario, OffsetDateTime.now(clock));
        return n==1 ? "Meta compartilhada. Consulte /metas." : "Convite inválido ou expirado.";
    }
}
