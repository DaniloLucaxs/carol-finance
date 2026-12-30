package com.carolfinance.movimentacao;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"CAROL_MODELO=", "CAROL_SENHA_LOCAL=ficticia-testes"})
@ActiveProfiles("test")
@Transactional
class BotTest {
    @Autowired Conversa bot;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired Interpretador ia;
    int n;

    Conversa.Resposta enviar(String texto) {
        return bot.processar(1,++n,10,"local",texto,false);
    }

    Conversa.Resposta confirmar(Conversa.Resposta resposta) {
        return bot.processar(1,++n,10,"local",resposta.botoes()[0].split("[|]")[1],true);
    }

    int total() {
        entityManager.flush();
        return db.queryForObject("select count(*) from movimentacoes",Integer.class);
    }

    @Test void loteAtomicoEReentrega() {
        var p = enviar("Gastei 35,90 no Uber; gasto 50 Mercado");
        assertTrue(p.texto().contains("Transporte"));
        assertEquals(0,total());
        assertNull(bot.processar(1,n,10,"local","gasto 1 Teste",false));
        assertTrue(confirmar(p).texto().contains("Registro concluído"));
        assertTrue(confirmar(p).texto().contains("expirou"));
        assertEquals(2,total());
        assertTrue(enviar("mes").texto().contains("85,90"));
    }

    @Test void cancelaEInvalidaAntigas() {
        var anterior = enviar("recebi 2.000,00 Salário");
        var nova = enviar("gasto 10 Teste");
        confirmar(anterior);
        bot.processar(1,++n,10,"local",nova.botoes()[1].split("[|]")[1],true);
        confirmar(nova);
        assertEquals(0,total());
    }

    @Test void planejamento() {
        confirmar(enviar("limite 500"));
        assertTrue(enviar("simular 350").texto().contains("150,00"));
        confirmar(enviar("meta 1000 2099-10-01 Viagem"));
        confirmar(enviar("guardar 100 Viagem"));
        assertTrue(enviar("metas").texto().contains("10.00%"));
        assertEquals(0,total());
    }

    @Test void somentePrivadoEAutorizado() {
        var telegram = new Telegram(bot,json,"1:ficticio","10=local");
        String msg = """
                {"update_id":1,"message":{"from":{"id":10},"chat":{"type":"private","id":10},"text":"/start"}}
                """;
        assertNull(telegram.tratar(1,json.readTree(msg.replace("private","group"))));
        assertNull(telegram.tratar(1,json.readTree(msg.replace("10","11"))));
        assertTrue(telegram.tratar(1,json.readTree(msg)).containsKey("reply_markup"));
        assertNull(telegram.tratar(1,json.readTree(msg)));
    }

    @Test void springAiRejeitaValorInventado() {
        String chamada = """
                [{"function":{"name":"preparar","arguments":{"itens":[{"tipo":"DESPESA",
                "valor":35.00,"descricao":"Uber","categoria":"Transporte","data":"2026-01-01"}]}}}]
                """;
        var alvo = new Interpretador.Ferramentas();
        var tools = ToolCallbacks.from(alvo);
        assertEquals(2,tools.length);
        assertNull(ia.aplicar("Uber 20",json.readTree(chamada),tools,alvo));
        assertEquals(1,ia.aplicar("Uber 35",json.readTree(chamada),tools,alvo).itens.size());
        assertEquals(0,total());
    }

    @Test void botaoAceitaRespostaCurta() {
        bot.processar(1,++n,10,"local","gasto",true);
        confirmar(enviar("35 Uber"));
        assertEquals(1,total());
        assertTrue(enviar("categorias").texto().contains("Transporte"));
    }

    @Test void botaoNaoAutorizaOutroRemetente() {
        var proposta = enviar("gasto 10 Cinema");
        var acao = proposta.botoes()[0].split("[|]")[1];
        bot.processar(1,++n,11,"local",acao,true);
        enviar("/cancelar");
        confirmar(proposta);
        assertEquals(0,total());
    }

    @Test void desfazLoteUmaVez() {
        var resultado = confirmar(enviar("gasto 30 Mercado; gasto 20 Uber"));
        assertEquals(2,total());
        assertTrue(confirmar(resultado).texto().contains("Lote desfeito"));
        assertEquals(0,total());
        assertTrue(confirmar(resultado).texto().contains("expirou"));
    }

    @Test void revisaoExpiradaNaoGrava() {
        var r = enviar("gasto 12 Cinema");
        db.update("update telegram_pendencias set expira = CURRENT_TIMESTAMP - interval '1' day");
        assertTrue(confirmar(r).texto().contains("expirou"));
        assertEquals(0,total());
    }

    @Test void edicaoImpedeReversaoParcial() {
        var r = confirmar(enviar("gasto 30 Mercado; gasto 20 Uber"));
        entityManager.flush();
        entityManager.clear();
        db.update("update movimentacoes set valor=25 where descricao='Uber'");
        assertTrue(confirmar(r).texto().contains("mudou"));
        assertEquals(2,total());
    }
    @Autowired java.time.Clock clock;

    @Test void dataBrasileiraEConvitePrivado() {
        assertTrue(enviar("meta 100 31/02/2099 Viagem").texto().contains("data válida"));
        assertTrue(enviar("meta 100 01/01/2000 Viagem").texto().contains("hoje"));
        confirmar(enviar("meta 100 01/10/2099 Viagem"));
        confirmar(enviar("meta 100 01/10/2099 Particular"));
        db.update("insert into usuarios(login) values ('carol'), ('outro')");
        var convite = enviar("/convidar carol Viagem").texto().split("\n")[1];
        assertTrue(bot.processar(1,++n,12,"outro",convite,false).texto().contains("inválido"));
        assertTrue(bot.processar(1,++n,11,"carol",convite,false).texto().contains("compartilhada"));
        assertTrue(bot.processar(1,++n,11,"carol",convite,false).texto().contains("inválido"));
        var resposta = bot.processar(1,++n,11,"carol","guardar 50 Viagem",false);
        bot.processar(1,++n,11,"carol",resposta.botoes()[0].split("[|]")[1],true);
        assertFalse(bot.processar(1,++n,11,"carol","metas",false).texto().contains("Particular"));
        assertTrue(enviar("metas").texto().contains("50.00%"));
        assertEquals(0,total());
    }

    @Test void lembreteVoluntario() {
        assertFalse(bot.reservarLembrete("local"));
        enviar("/lembrete " + java.time.LocalDate.now(clock).getDayOfWeek().getValue()+" 0");
        assertTrue(bot.reservarLembrete("local"));
        assertFalse(bot.reservarLembrete("local"));
        enviar("/lembrete off");
        assertEquals(0,db.queryForObject("select count(*) from lembretes",Integer.class));
    }
    @Test void relatorioFiltraESeparaDespesas() {
        confirmar(enviar("gasto 35,50 Uber / Transporte / PIX / IMPORTANTE; gasto 20 Lanche"));
        confirmar(enviar("receita 5000 Salário"));
        var dados = enviar("/relatorio dia Uber").texto();
        assertTrue(dados.contains("PIX"));
        assertTrue(dados.contains("IMPORTANTE"));
        assertTrue(dados.contains("35,50"));
        assertFalse(dados.contains("Lanche"));
        assertTrue(enviar("/relatorio semana").texto().contains("55,50"));
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="TESTE_OLLAMA",matches=".+")
    void modeloRealConsultaSemGravar() {
        var modelo = new Interpretador(json,System.getenv("TESTE_OLLAMA"));
        var f = modelo.entender("Consulte meu saldo do mês atual",java.time.LocalDate.now(clock));
        assertNotNull(f);
        assertEquals("mes",f.consulta);
        assertEquals(0,total());
    }
    @Test void parcelasConservamCentavosESomenteBaixaGeraGasto() {
        confirmar(enviar("/parcelar 100 3 31/01/2099 Roxo Curso"));
        assertTrue(enviar("/agenda 2099-01").texto().contains("33,34"));
        assertTrue(enviar("/agenda 2099-02").texto().contains("28/02/2099"));
        assertTrue(enviar("/agenda 2099-03").texto().contains("31/03/2099"));
        assertEquals(new java.math.BigDecimal("100.00"),db.queryForObject(
                "select sum(valor) from previsoes",java.math.BigDecimal.class));
        var id = db.queryForObject("select min(id) from previsoes",Long.class);
        assertEquals(0,total());
        db.update("insert into usuarios(login) values ('outro')");
        var negada = bot.processar(1,++n,11,"outro","/pagar "+id,false);
        assertFalse(negada.texto().contains("curso"));
        var pagamento = enviar("/pagar "+id);
        confirmar(pagamento);
        confirmar(pagamento);
        assertFalse(enviar("/pagar "+id).texto().contains("curso"));
        assertEquals(1,total());
        assertTrue(enviar("/mes").texto().contains("33,34"));
        assertFalse(enviar("/agenda 2099-01").texto().contains("curso"));
    }

    @Test void previsaoTransferenciaESimulacaoNaoSaoConsumo() {
        confirmar(enviar("/renda 3000"));
        confirmar(enviar("/fixa 100 2 01/10/2099 Banco Internet"));
        confirmar(enviar("/teto 500 Transporte"));
        confirmar(enviar("/transferir 200 Banco Carteira"));
        var previsao = enviar("/agenda 2099-10").texto();
        assertTrue(previsao.contains("2.900,00"));
        assertTrue(previsao.contains("500,00"));
        assertTrue(enviar("/agenda").texto().contains("carteira"));
        confirmar(enviar("/limite 1000"));
        assertTrue(enviar("/simular 100 3").texto().contains("966,66"));
        assertEquals(0,total());
        assertEquals(2,db.queryForObject("select count(*) from previsoes",Integer.class));
        assertTrue(enviar("/parcelar 0,01 2 01/10/2099 Banco Compra").texto().contains("Confira os campos"));
    }
    @Test void preferenciasIndividuaisESemDependenciaDoModelo() {
        assertTrue(enviar("/ia").texto().contains("desativada"));
        confirmar(enviar("/prioridade essencial Transporte"));
        assertTrue(enviar("gasto 35 Uber").texto().contains("ESSENCIAL"));
        assertTrue(enviar("gasto 35 Uber / Transporte / PIX / AJUSTAVEL").texto().contains("AJUSTAVEL"));
        db.update("insert into usuarios(login) values ('outro')");
        assertTrue(bot.processar(1,++n,12,"outro","gasto 35 Uber",false).texto().contains("REVISAR"));
        assertEquals(0,total());
    }
}
