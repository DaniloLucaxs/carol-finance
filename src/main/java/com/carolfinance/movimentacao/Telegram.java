package com.carolfinance.movimentacao;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@org.springframework.context.annotation.Profile("!test")
@Component
class Telegram {
    private static final Logger LOG = LoggerFactory.getLogger(Telegram.class);
    private final Conversa conversa;
    private final ObjectMapper json;
    private final String token;
    private final Map<Long,String> contas = new HashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private Thread thread;

    Telegram(Conversa conversa, ObjectMapper json, @Value("${TELEGRAM_TOKEN:}") String token,
             @Value("${TELEGRAM_CONTAS:}") String vinculos) {
        this.conversa = conversa;
        this.json = json;
        this.token = token;
        if (token.isBlank()) return;
        if (!token.matches("[1-9][0-9]{0,17}:[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Confira TELEGRAM_TOKEN");
        if (!vinculos.isBlank()) {
            for (String item : vinculos.split(",")) {
                if (!item.strip().matches("[1-9][0-9]{0,17}=[a-z0-9_]{3,40}"))
                    throw new IllegalArgumentException("Confira TELEGRAM_CONTAS");
                var par = item.strip().split("=");
                if (contas.containsValue(par[1]) || contas.put(Long.parseLong(par[0]),par[1])!=null)
                    throw new IllegalArgumentException("Vínculo duplicado");
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void iniciar() {
        if (!token.isBlank()) LOG.info("Telegram ativo em modo privado com {} vínculo(s)", contas.size());
        if (!token.isBlank()) thread = Thread.ofVirtual().name("carol-telegram").start(this::poll);
    }

    @PreDestroy
    void encerrar() {
        if (thread != null) thread.interrupt();
    }

    URI endpoint(String metodo) {
        return URI.create("https://api.telegram.org/bot"+token+"/"+metodo);
    }

    private JsonNode chamar(String metodo, Object dados) throws IOException, InterruptedException {
        var req = HttpRequest.newBuilder(endpoint(metodo))
                .timeout(Duration.ofSeconds(35)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(dados))).build();
        var resposta = http.send(req,HttpResponse.BodyHandlers.ofString());
        if (resposta.statusCode()!=200) {
            LOG.warn("Telegram {} retornou HTTP {}",metodo,resposta.statusCode());
            throw new IOException();
        }
        var body = json.readTree(resposta.body());
        if (!body.path("ok").asBoolean(false)) throw new IOException();
        return body.path("result");
    }

    private void poll() {
        long offset = 0;
        long proximaRevisao = 0;
        long bot = Long.parseLong(token.split(":")[0]);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                if (System.currentTimeMillis() >= proximaRevisao) {
                    proximaRevisao = System.currentTimeMillis() + 60000;
                    for (var conta : contas.entrySet()) {
                        if (conversa.reservarLembrete(conta.getValue())) {
                            try {
                                chamar("sendMessage", Map.of("chat_id",conta.getKey(),"text",
                                        "💜 Hora da revisão. Veja /semana, /metas e /orcamento. Desative em /lembrete off"));
                            } catch (IOException ex) { LOG.warn("Falha ao enviar lembrete semanal."); }
                        }
                    }
                }
                var lote = chamar("getUpdates",Map.of("offset",offset,"timeout",25,"limit",5,
                        "allowed_updates",List.of("message","callback_query")));
                for (var update : lote) {
                    var cb = update.path("callback_query");
                    if (cb.isObject()) {
                        try { chamar("answerCallbackQuery",Map.of("callback_query_id", cb.path("id").asString())); }
                        catch (IOException ignored) { /* clique antigo */ }
                    }
                    var envio = tratar(bot,update);
                    if (envio!=null) {
                        for (int tentativa=1; tentativa<=3; tentativa++) {
                            try { chamar("sendMessage",envio); break; }
                            catch (IOException ex) { Thread.sleep(1500L * tentativa); }
                        }
                    }
                    offset = update.path("update_id").asLong()+1;
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (Exception ex) {
                LOG.warn("Telegram indisponível. Nova tentativa em 10 segundos.");
                try { Thread.sleep(10000); } catch (InterruptedException stop) { Thread.currentThread().interrupt(); }
            }
        }
    }

    Map<String,Object> tratar(long bot, JsonNode update) {
        var cb = update.path("callback_query");
        boolean clique = cb.isObject();
        var mensagem = (clique ? cb : update).path("message");
        long pessoa = (clique ? cb : mensagem).path("from").path("id").asLong(0);
        var chat = mensagem.path("chat");
        if (pessoa<=0 || !"private".equals(chat.path("type").asString("")) || chat.path("id").asLong(0)!=pessoa)
            return null;
        String entrada = clique ? cb.path("data").asString("") : mensagem.path("text").asString("");
        var usuario = contas.get(pessoa);
        if (usuario==null && (clique || !entrada.equals("/id"))) return null;
        Conversa.Resposta resposta;
        try {
            resposta = conversa.processar(bot,update.path("update_id").asLong(),pessoa,usuario,entrada,clique);
        } catch (ResponseStatusException ex) {
            resposta = new Conversa.Resposta(ex.getStatusCode().value()==404
                    ? "Confira a meta ou defina um orçamento mensal. Exemplo: limite 2000"
                    : "Confira os valores e o prazo.", "Definir limite|limite","Menu|menu");
        } catch (RuntimeException ex) {
            LOG.warn("Falha no processamento do Telegram ({})",ex.getClass().getSimpleName());
            resposta = new Conversa.Resposta("Não consegui concluir. Confira o extrato antes de repetir.","Menu|menu");
        }
        if (resposta == null) return null;
        var teclado = new ArrayList<List<Map<String,String>>>();
        for (String botao : resposta.botoes()) {
            String[] partes = botao.split("\\|",2);
            if (teclado.isEmpty() || teclado.getLast().size()==2) teclado.add(new ArrayList<>());
            teclado.getLast().add(Map.of("text",partes[0],"callback_data",partes[1]));
        }
        var texto = resposta.texto();
        return Map.of("chat_id",pessoa,"text",texto.length()>4000 ? texto.substring(0,3980)+"…" : texto,
                "reply_markup",Map.of("inline_keyboard",teclado));
    }
}
