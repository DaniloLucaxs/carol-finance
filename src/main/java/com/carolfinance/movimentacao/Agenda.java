package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.carolfinance.movimentacao.Conversa.brl;

@Service
class Agenda {
    record Acao(String tipo, BigDecimal valor, String conta, String nome, LocalDate dia, int vezes, long id) {}
    record Parcela(long id, String conta, String descricao, LocalDate vencimento, BigDecimal valor, boolean cartao) {}

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private final JdbcTemplate db;
    private final MovimentacaoService movimentos;
    private final PlanejamentoService planos;

    Agenda(JdbcTemplate db, MovimentacaoService movimentos, PlanejamentoService planos) {
        this.db = db;
        this.movimentos = movimentos;
        this.planos = planos;
    }

    static final String GUIA = """
            🗓 Planejamento • exemplos
            /renda 3000
            /teto 400 Transporte
            /prioridade essencial Moradia
            /fixa 900 12 10/01/2027 Banco Aluguel
            /parcelar 1000 3 10/01/2027 Roxo Celular
            /agenda 2027-01
            /pagar 1
            /remover 1
            /transferir 100 Banco Carteira
            /simular 1000 3
            Use apelidos sem espaços ou números para as contas. Na fixa informe valor mensal e meses. Na compra informe valor total e parcelas. A data é o primeiro vencimento.""";

    static BigDecimal parcela(BigDecimal total, int vezes, int indice) {
        if (vezes<1 || vezes>60) throw new IllegalArgumentException();
        var base = total.divide(BigDecimal.valueOf(vezes),2,RoundingMode.DOWN);
        if (base.signum()==0) throw new IllegalArgumentException();
        int extras = total.subtract(base.multiply(BigDecimal.valueOf(vezes))).movePointRight(2).intValueExact();
        return indice<extras ? base.add(new BigDecimal("0.01")) : base;
    }

    private static String apelido(String valor) {
        if (!valor.matches("[\\p{L}_-]{1,30}")) throw new IllegalArgumentException();
        return valor;
    }

    Acao preparar(String u, String cmd, LocalDate hoje) {
        var a = cmd.split("\\s+",6);
        if (a.length<2) throw new IllegalArgumentException();
        if (Set.of("pagar","remover").contains(a[0]) && a.length==2) {
            var p = buscar(u,Long.parseLong(a[1]),false);
            if (p==null) throw new IllegalArgumentException();
            return new Acao(a[0],p.valor(),p.conta(),p.descricao(),p.vencimento(),1,p.id());
        }
        if (a[0].equals("prioridade") && a.length>=3) {
            String categoria = cmd.split("\\s+",3)[2];
            if (categoria.length()>60) throw new IllegalArgumentException();
            var prioridade = Prioridade.valueOf(a[1].toUpperCase(Locale.ROOT));
            return new Acao("prioridade",null,prioridade.name(),categoria,hoje,1,0);
        }
        var valor = Interpretador.dinheiro(a[1]);
        if (a[0].equals("renda") && a.length==2)
            return new Acao("renda",valor,"","mensal prevista",hoje,1,0);
        if (a[0].equals("teto") && a.length>=3) {
            String categoria = cmd.split("\\s+",3)[2];
            if (categoria.length()>60) throw new IllegalArgumentException();
            return new Acao("teto",valor,"",categoria,hoje,1,0);
        }
        if (a[0].equals("transferir") && a.length==4 && !a[2].equals(a[3]))
            return new Acao("transferir",valor,apelido(a[2]),apelido(a[3]),hoje,1,0);
        if (Set.of("fixa","parcelar").contains(a[0]) && a.length==6 && a[5].length()<=75) {
            int n = Integer.parseInt(a[2]);
            var dia = LocalDate.parse(a[3],DATA);
            if (dia.isBefore(hoje) || n<1 || n>60) throw new IllegalArgumentException();
            if (a[0].equals("parcelar")) parcela(valor,n,0);
            return new Acao(a[0],valor,apelido(a[4]),a[5],dia,n,0);
        }
        throw new IllegalArgumentException();
    }

    String revisar(Acao a) {
        if (a.tipo().equals("prioridade")) return "Novos gastos em "+a.nome()+" • "+a.conta();
        var detalhe = switch (a.tipo()) {
            case "fixa" -> " por mês durante "+a.vezes()+" mês(es)";
            case "parcelar" -> " no total em "+a.vezes()+"x sem juros";
            case "transferir" -> " entre contas próprias, fora do consumo";
            case "pagar" -> " • lançar despesa hoje, vencimento";
            case "remover" -> " • excluir só esta previsão";
            default -> " • referência mensal, sem lançamento";
        };
        return a.tipo()+" • "+a.conta()+(a.tipo().equals("transferir")?" → ":" ")+a.nome()+
                " • "+brl(a.valor())+detalhe+" • "+DATA.format(a.dia());
    }

    private static final org.springframework.jdbc.core.RowMapper<Parcela> MAPEAR = (r,i) ->
            new Parcela(r.getLong("id"),r.getString("conta"),r.getString("descricao"),
                    r.getObject("vencimento",LocalDate.class),r.getBigDecimal("valor"),r.getBoolean("cartao"));

    private Parcela buscar(String u, long id, boolean travar) {
        return db.query("select * from previsoes where usuario=? and id=? and movimento is null"+
                (travar ? " for update" : ""),MAPEAR,u,id).stream().findFirst().orElse(null);
    }

    @Transactional
    public String executar(String u, Acao a, UUID chave, LocalDate hoje) {
        switch (a.tipo()) {
            case "prioridade" -> {
                db.update("delete from preferencias where usuario=? and categoria=?",u,a.nome());
                db.update("insert into preferencias(usuario,categoria,prioridade) values(?,?,?)",u,a.nome(),a.conta());
            }
            case "renda" -> db.update("update usuarios set renda_prevista=? where login=?",a.valor(),u);
            case "teto" -> {
                db.update("delete from tetos where usuario=? and categoria=?",u,a.nome());
                db.update("insert into tetos(usuario,categoria,limite) values(?,?,?)",u,a.nome(),a.valor());
            }
            case "transferir" -> db.update("""
                    insert into transferencias(id,usuario,origem,destino,valor,data) values(?,?,?,?,?,?)
                    """,chave,u,a.conta(),a.nome(),a.valor(),a.dia());
            case "fixa","parcelar" -> {
                boolean cartao = a.tipo().equals("parcelar");
                for (int i=0;i<a.vezes();i++) {
                    var valor = cartao ? parcela(a.valor(),a.vezes(),i) : a.valor();
                    db.update("""
                            insert into previsoes(usuario,conta,descricao,vencimento,valor,cartao)
                            values(?,?,?,?,?,?)
                            """,u,a.conta(),a.nome()+" "+(i+1)+"/"+a.vezes(),a.dia().plusMonths(i),valor,cartao);
                }
            }
            case "pagar","remover" -> {
                var p = buscar(u,a.id(),true);
                if (p==null) return "Previsão já baixada ou removida.";
                if (a.tipo().equals("remover")) {
                    db.update("delete from previsoes where usuario=? and id=?",u,p.id());
                } else {
                    var m = movimentos.registrar(u,new NovaMovimentacao(p.descricao(),Tipo.DESPESA,p.valor(),
                            p.cartao()?"Cartão":"Fixas",hoje,p.cartao()?Pagamento.CREDITO:null,null));
                    db.update("update previsoes set movimento=? where usuario=? and id=?",m.id(),u,p.id());
                }
            }
            default -> throw new IllegalArgumentException();
        }
        return "✅ Salvo. Confira /agenda "+YearMonth.from(a.dia());
    }

    Prioridade preferencia(String u, String categoria) {
        return db.queryForList("select prioridade from preferencias where usuario=? and categoria=?",
                String.class,u,categoria.toLowerCase(Locale.ROOT)).stream().findFirst()
                .map(Prioridade::valueOf).orElse(Prioridade.REVISAR);
    }

    private List<Parcela> abertas(String u, YearMonth mes) {
        return db.query("""
                select * from previsoes where usuario=? and movimento is null and vencimento between ? and ?
                order by vencimento,id
                """,MAPEAR,u,mes.atDay(1),mes.atEndOfMonth());
    }

    String consultar(String u, YearMonth mes) {
        var t = new StringBuilder("🗓 "+mes+" • em aberto");
        var total = BigDecimal.ZERO;
        var faturas = new TreeMap<String,BigDecimal>();
        for (var p : abertas(u,mes)) {
            t.append("\n#").append(p.id()).append(" ").append(DATA.format(p.vencimento())).append(" ")
                    .append(p.conta()).append(" • ").append(p.descricao()).append(" ").append(brl(p.valor()));
            total = total.add(p.valor());
            if (p.cartao()) faturas.merge(p.conta(),p.valor(),BigDecimal::add);
        }
        t.append("\nPrevisto pendente ").append(brl(total));
        faturas.forEach((k,v)->t.append("\nFatura pendente ").append(k).append(" ").append(brl(v)));
        var gastos = planos.categorias(u,mes);
        var realizado = gastos.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add);
        t.append("\nGasto realizado ").append(brl(realizado));
        var renda = db.queryForObject("select renda_prevista from usuarios where login=?",BigDecimal.class,u);
        if (renda!=null) t.append("\nRenda prevista ").append(brl(renda)).append("\nProjeção após gastos e pendências ")
                .append(brl(renda.subtract(realizado).subtract(total)));
        db.query("select categoria,limite from tetos where usuario=? order by categoria",rs->{
            var k = rs.getString(1);
            t.append("\n").append(k).append(" • ").append(brl(gastos.getOrDefault(k,BigDecimal.ZERO)))
                    .append(" de ").append(brl(rs.getBigDecimal(2)));
        },u);
        db.query("select origem,destino,valor from transferencias where usuario=? and data between ? and ?",rs->{
            t.append("\nTransferência ").append(rs.getString(1)).append(" → ").append(rs.getString(2))
                    .append(" ").append(brl(rs.getBigDecimal(3)));
        },u,mes.atDay(1),mes.atEndOfMonth());
        return t+"\n/pagar ID para baixar uma vez. Não lance a fatura à parte.";
    }

    String simular(String u, YearMonth mes, BigDecimal valor, int n) {
        var t = new StringBuilder("Simulação sem juros • "+brl(valor)+" em "+n+"x");
        parcela(valor,n,0);
        var metas = planos.metas(u);
        for (int i=0;i<n;i++) {
            var ref = mes.plusMonths(i);
            var parte = parcela(valor,n,i);
            t.append("\n").append(ref).append(" • ").append(brl(parte));
            var limites = db.queryForList("select limite from orcamentos where usuario=? and mes=?",
                    BigDecimal.class,u,ref.atDay(1));
            if (limites.isEmpty()) { t.append(" • sem orçamento"); continue; }
            var livre = planos.orcamento(u,ref).disponivel().subtract(parte);
            for (var p : abertas(u,ref)) livre = livre.subtract(p.valor());
            var aportes = BigDecimal.ZERO;
            for (var m : metas) if (m.aporteMensal()!=null && !YearMonth.from(m.prazo()).isBefore(ref))
                aportes = aportes.add(m.aporteMensal());
            t.append(" • após pendências e aportes sugeridos ").append(brl(livre.subtract(aportes)));
        }
        return t+"\nNada foi registrado.";
    }
}
