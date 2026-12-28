package com.carolfinance.movimentacao;

import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

@Service
class Conversa {
    record Resposta(String texto, String... botoes) {}
    private static final String[] MENU = {"💸 Gasto|gasto","💰 Receita|receita","📊 Meu mês|mes",
            "📆 Semana|semana","📋 Extrato|extrato","🏷 Categorias|categorias","💜 Orçamento|orcamento",
            "🛍 Simular|simular","🎯 Metas|metas","Ajuda|ajuda"};
    private static final Pattern ITEM = Pattern.compile(
            "(?iu)^(gastei|paguei|recebi|gasto|receita)\\s+(?:r\\$\\s*)?([0-9.,]+)\\s+(?:(?:de|na|no|com)\\s+)?(.+)$");
    private final MovimentacaoService movimentos;
    private final PlanejamentoService planos;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final Validator validator;
    private final Interpretador ia;
    private final Clock clock;

    Conversa(MovimentacaoService movimentos, PlanejamentoService planos, JdbcTemplate db,
             ObjectMapper json, Validator validator, Interpretador ia, Clock clock) {
        this.movimentos = movimentos;
        this.planos = planos;
        this.db = db;
        this.json = json;
        this.validator = validator;
        this.ia = ia;
        this.clock = clock;
    }

    private static String brl(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(v);
    }

    private Resposta voltar(String texto) {
        return new Resposta(texto, "Menu|menu");
    }

    @Transactional
    public Resposta processar(long bot, long evento, long remetente, String usuario, String texto, boolean clique) {
        if (db.queryForObject("select count(*) from telegram_eventos where bot=? and evento=?",
                Integer.class, bot, evento) > 0) return null;
        db.update("insert into telegram_eventos(bot,evento) values (?,?)", bot, evento);
        if (texto.equals("/id") && !clique) return voltar("Seu ID do Telegram é " + remetente);
        if (usuario == null || db.queryForObject("select count(*) from usuarios where login=?", Integer.class, usuario)==0)
            return null;
        var hoje = LocalDate.now(clock);
        var agora = OffsetDateTime.now(clock);
        db.update("delete from telegram_pendencias where expira<=?", agora);
        db.update("delete from telegram_contexto where expira<=?", agora);
        db.update("delete from telegram_reversoes where expira<=?", agora);
        if (clique && texto.startsWith("desfazer:")) {
            var chave = UUID.fromString(texto.substring(9));
            var lote = db.queryForList("""
                    select registros from telegram_reversoes where chave=? and bot=? and remetente=?
                    and usuario=? and expira>? for update
                    """, String.class, chave, bot, remetente, usuario, agora);
            if (lote.isEmpty()) return voltar("Esse lote já foi desfeito ou expirou.");
            var registros = json.readValue(lote.getFirst(), MovimentacaoResposta[].class);
            for (var item : registros) {
                if (db.queryForList("select id from movimentacoes where usuario=? and id=? for update",
                        usuario, item.id()).isEmpty() || !item.equals(movimentos.consultar(usuario,item.id()))) {
                    return voltar("O lançamento mudou. Confira o extrato antes de corrigir.");
                }
            }
            for (var item : registros) movimentos.excluir(usuario,item.id());
            db.update("delete from telegram_reversoes where chave=?", chave);
            return voltar("Lote desfeito. Removi " + registros.length + " lançamento(s).");
        }
        var modo = db.queryForList("select modo from telegram_contexto where bot=? and remetente=? and usuario=?",
                String.class, bot, remetente, usuario);
        db.update("delete from telegram_contexto where bot=? and remetente=?",bot,remetente);
        if (!clique && !modo.isEmpty() && texto.strip().matches("[0-9].*")) {
            texto = modo.getFirst() + " " + texto.strip();
        }
        if (clique && Set.of("gasto","receita","simular","limite","meta","guardar").contains(texto)) {
            db.update("insert into telegram_contexto(bot,remetente,usuario,modo,expira) values(?,?,?,?,?)",
                    bot,remetente,usuario,texto,agora.plusMinutes(10));
            return voltar(switch (texto) {
                case "gasto" -> "Quanto e com o quê? Exemplo: 35 Uber ou 35 Uber / Transporte";
                case "receita" -> "Quanto e de onde? Exemplo: 3000 Salário / Trabalho";
                case "limite" -> "Qual será o teto de gastos deste mês? Exemplo: 2000";
                case "meta" -> "Envie valor, data e nome. Exemplo: 10000 2027-10-01 Viagem";
                case "guardar" -> "Quanto e para qual meta? Exemplo: 100 Viagem";
                default -> "Qual o preço à vista? Exemplo: 300";
            });
        }
        if (clique && (texto.startsWith("ok:") || texto.startsWith("cancelar:"))) {
            var chave = UUID.fromString(texto.split(":")[1]);
            var pendente = db.queryForList("""
                    select proposta from telegram_pendencias where bot=? and remetente=? and usuario=?
                    and chave=? and expira > ? for update
                    """, String.class, bot, remetente, usuario, chave, OffsetDateTime.now(clock));
            if (pendente.isEmpty()) return voltar("Essa confirmação expirou ou já foi usada.");
            limpar(bot, remetente);
            if (texto.startsWith("cancelar:")) return voltar("Cancelado. Pode enviar a mensagem corrigida.");
            return salvar(bot, remetente, usuario, json.readValue(pendente.getFirst(), Proposta.class), chave);
        }
        if (texto.isBlank() || texto.length() > 700) return voltar("Envie uma mensagem curta.");
        String cmd = texto.strip().toLowerCase(Locale.ROOT).replaceFirst("^/", "");
        if (cmd.equals("cancelar") || cmd.equals("menu") || cmd.equals("start")) limpar(bot, remetente);
        var consulta = consultar(usuario, cmd, hoje);
        if (consulta != null) return consulta;
        if (clique) return voltar("Abra o menu atualizado.");
        if (cmd.matches(".*(fatura|transferência|transferencia|parcelad|parcelas).*"))
            return voltar("Para evitar duplicidade, não registro faturas, transferências ou parcelas pelo chat.");
        try {
            Proposta p = null;
            if (cmd.startsWith("simular ")) {
                var s = planos.simular(usuario, YearMonth.from(hoje), Interpretador.dinheiro(cmd.substring(8).strip()));
                return voltar("Simulação • " + brl(s.compra()) + "\n" +
                        (s.cabeNoOrcamento() ? "Sobrariam " + brl(s.disponivelDepois()) :
                        "Limite excedido em " + brl(s.disponivelDepois().abs())) + "\nNada foi registrado.");
            }
            if (cmd.startsWith("limite ")) {
                p = new Proposta(null, Interpretador.dinheiro(cmd.substring(7).strip()), null, hoje, null);
            } else if (cmd.startsWith("meta ")) {
                var partes = texto.strip().replaceFirst("^/", "").split("\\s+", 4);
                if (partes.length != 4 || partes[3].length()>100) return consultar(usuario,"metas",hoje);
                var prazo = LocalDate.parse(partes[2]);
                if (prazo.isBefore(hoje)) return voltar("Informe um prazo a partir de hoje.");
                p = new Proposta(null, Interpretador.dinheiro(partes[1]), partes[3], prazo, null);
            } else if (cmd.startsWith("guardar ")) {
                var partes = cmd.split("\\s+",3);
                if (partes.length!=3) return consultar(usuario,"metas",hoje);
                var metas = planos.metas(usuario).stream().filter(m->m.nome().equalsIgnoreCase(partes[2])).toList();
                if (metas.size()!=1) return voltar("Preciso de uma meta com nome único. Confira em Metas.");
                var meta = metas.getFirst();
                p = new Proposta(null, Interpretador.dinheiro(partes[1]), meta.nome(), hoje, meta.id());
                if (p.valor().compareTo(meta.restante())>0) return voltar("Faltam só " + brl(meta.restante()));
            } else {
                p = interpretar(texto.strip().replaceFirst("^/", ""), hoje);
                if (p == null) {
                    var resposta = ia.entender(texto, hoje);
                    if (resposta == null) return consultar(usuario, "ajuda", hoje);
                    if (resposta.consulta != null) return consultar(usuario, resposta.consulta, hoje);
                    p = Proposta.lote(resposta.itens);
                }
            }
            return revisar(bot, remetente, usuario, p, hoje);
        } catch (IllegalArgumentException | ArithmeticException | DateTimeException ex) {
            return voltar("Confira o valor e a data. Exemplo: gasto 35,90 Uber");
        }
    }

    private Proposta interpretar(String texto, LocalDate hoje) {
        var itens = new ArrayList<NovaMovimentacao>();
        for (String linha : texto.split("[;\\n]", -1)) {
            var m = ITEM.matcher(linha.strip());
            if (!m.matches() || m.group(3).matches(".*[0-9?].*") || m.group(3).matches("(?iu).*(amanhã|semana passada|anteontem).*")) return null;
            var tipo = m.group(1).toLowerCase(Locale.ROOT).startsWith("rec") ? Tipo.RECEITA : Tipo.DESPESA;
            var data = m.group(3).matches("(?iu).* ontem$") ? hoje.minusDays(1) : hoje;
            var campos = m.group(3).replaceFirst("(?iu) (ontem|hoje)$","").split("/",2);
            String nome = campos[0].strip();
            String categoria = campos.length==2 ? campos[1].strip() :
                    nome.matches("(?iu).*(uber|taxi|ônibus).*") ? "Transporte" :
                    nome.matches("(?iu).*(mercado|lanche|almoço).*") ? "Alimentação" : "Outros";
            itens.add(new NovaMovimentacao(nome, tipo, Interpretador.dinheiro(m.group(2)), categoria, data));
        }
        return Proposta.lote(itens);
    }

    private void limpar(long bot, long remetente) {
        db.update("delete from telegram_pendencias where bot=? and remetente=?",bot,remetente);
    }

    private Resposta revisar(long bot, long remetente, String usuario, Proposta p, LocalDate hoje) {
        var texto = new StringBuilder("Confira antes de salvar\n");
        if (p.itens()!=null) {
            if (p.itens().isEmpty() || p.itens().size()>8) return voltar("Envie entre 1 e 8 lançamentos.");
            for (var i : p.itens()) {
                if (i==null || !validator.validate(i).isEmpty() || i.data().isAfter(hoje))
                    return voltar("Confira os dados. Aceito gastos e receitas já realizados.");
                texto.append("\n").append(i.tipo()).append(" • ").append(brl(i.valor())).append(" • ")
                        .append(i.descricao()).append(" / ").append(i.categoria()).append(" • ").append(i.data());
            }
        } else if (p.valor()!=null) {
            texto.append(p.meta()!=null ? "Aporte em " + p.nome() :
                    p.nome()!=null ? "Meta " + p.nome() + " até " + p.data() : "Limite de " + YearMonth.from(hoje))
                    .append(" • ").append(brl(p.valor()));
        } else return voltar("Faltam dados.");
        var chave = UUID.randomUUID();
        limpar(bot, remetente);
        db.update("insert into telegram_pendencias(bot,remetente,usuario,chave,proposta,expira) values(?,?,?,?,?,?)",
                bot,remetente,usuario,chave,json.writeValueAsString(p),OffsetDateTime.now(clock).plusMinutes(10));
        return new Resposta(texto + "\n\nVálido por 10 minutos.", "Confirmar|ok:"+chave,"Cancelar|cancelar:"+chave);
    }

    private Resposta salvar(long bot, long remetente, String usuario, Proposta p, UUID chave) {
        if (p.itens()!=null) {
            var registros = p.itens().stream().map(i -> movimentos.registrar(usuario,i)).toList();
            db.update("insert into telegram_reversoes(chave,bot,remetente,usuario,registros,expira) values(?,?,?,?,?,?)",
                    chave,bot,remetente,usuario,json.writeValueAsString(registros),OffsetDateTime.now(clock).plusMinutes(10));
            var ids = registros.stream().map(i -> "#" + i.id()).toList();
            return new Resposta("✅ Registro concluído • " + String.join(", ",ids),
                    "Desfazer lote (10 min)|desfazer:"+chave,"Meu mês|mes","Menu|menu");
        }
        if (p.meta()!=null) planos.contribuir(usuario,p.meta(),chave,p.valor());
        else if (p.nome()!=null) planos.criar(usuario,new PlanejamentoController.NovaMeta(p.nome(),p.valor(),p.data()));
        else planos.definir(usuario,YearMonth.from(p.data()),p.valor());
        return voltar("✅ Salvo.");
    }

    private Resposta consultar(String u, String cmd, LocalDate hoje) {
        var mes = YearMonth.from(hoje);
        var periodo = new Filtro(mes.atDay(1),mes.atEndOfMonth(),null);
        return switch (cmd) {
            case "start","menu","oi","cancelar" -> new Resposta("💜 Carol Finance\nO que você quer fazer?\n\nEscreva “Gastei 35 no Uber” ou escolha uma opção.", MENU);
            case "gasto","receita","ajuda","help" -> voltar("""
                    Envie um exemplo com seus valores
                    gasto 35 Uber / Transporte
                    recebi 2000 Salário / Trabalho
                    gasto 50 Mercado; gasto 20 Lanche
                    limite 2000
                    simular 300
                    meta 10000 2027-10-01 Viagem
                    guardar 100 Viagem

                    Você pode acrescentar ontem no fim de um lançamento. Não envie dados bancários.""");
            case "mes","mês","saldo","semana" -> {
                var r = movimentos.resumir(u,cmd.equals("semana") ? new Filtro(hoje.minusDays(6),hoje,null) : periodo);
                yield new Resposta((cmd.equals("semana") ? "Últimos 7 dias" : "📊 " + mes) +
                        "\nReceitas  " + brl(r.totalReceitas()) + "\nDespesas  " + brl(r.totalDespesas()) +
                        "\nSaldo  " + brl(r.saldo()) + "\nLançamentos  " + r.quantidadeMovimentacoes(),
                        "Orçamento|orcamento","Menu|menu");
            }
            case "categorias" -> {
                var texto = new StringBuilder("🏷 Despesas • " + mes);
                planos.categorias(u,mes).forEach((k,v)->texto.append("\n").append(k).append(" • ").append(brl(v)));
                yield voltar(texto.toString());
            }
            case "extrato" -> {
                var t = new StringBuilder("Últimos lançamentos");
                movimentos.listar(u,new Filtro(null,null,null)).stream().limit(10).forEach(i ->
                        t.append("\n#").append(i.id()).append(" ").append(i.descricao()).append(" ")
                        .append(i.tipo()==Tipo.RECEITA?"+":"−").append(brl(i.valor())));
                yield voltar(t.toString());
            }
            case "simular" -> voltar("Envie simular 300 para calcular o impacto no orçamento sem gravar uma compra.");
            case "orcamento","orçamento" -> {
                var r = planos.orcamento(u,mes);
                yield new Resposta("💜 " + mes + "\nLimite  " + brl(r.limite()) + "\nDisponível  " + brl(r.disponivel()) +
                        "\nPor dia  " + brl(r.mediaDiaria()), "Ajustar limite|limite","Simular|simular","Menu|menu");
            }
            case "metas" -> {
                var t = new StringBuilder("🎯 Minhas metas");
                planos.metas(u).forEach(m -> t.append("\n\n").append(m.nome()).append(" • ").append(m.percentual())
                        .append("%\n").append(brl(m.acumulado())).append(" de ").append(brl(m.alvo()))
                        .append("\n").append(m.aporteMensal()==null?"Prazo encerrado":brl(m.aporteMensal())+" por mês"));
                yield new Resposta(t.toString(), "Criar meta|meta","Guardar|guardar","Menu|menu");
            }
            default -> null;
        };
    }
}
