package com.carolfinance.movimentacao;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class Interpretador {
    private final ObjectMapper json;
    private final String modelo;
    private final URI endpoint;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static final Pattern NUMERO = Pattern.compile("(?<![0-9.,-])(?:[0-9]{1,3}(?:[.][0-9]{3})+|[0-9]+)(?:[,.][0-9]{1,2})?(?![0-9]|[.,][0-9])");

    @org.springframework.beans.factory.annotation.Autowired
    Interpretador(ObjectMapper json, @Value("${CAROL_MODELO:}") String modelo) {
        this(json, modelo, URI.create("http://127.0.0.1:11434/api/chat"));
    }

    Interpretador(ObjectMapper json, String modelo, URI endpoint) {
        this.endpoint = endpoint;
        this.json = json;
        this.modelo = modelo;
    }

    static BigDecimal dinheiro(String texto) {
        if (!NUMERO.matcher(texto).matches()) throw new IllegalArgumentException();
        if (texto.matches("\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?")) texto = texto.replace(".", "");
        var valor = new BigDecimal(texto.replace(',', '.')).setScale(2);
        if (valor.signum() <= 0 || valor.precision() > 15) throw new IllegalArgumentException();
        return valor;
    }

    // Uma instância por mensagem, sem acesso a contas, credenciais ou persistência.
    public static class Ferramentas {
        String consulta;
        List<NovaMovimentacao> itens;

        @Tool(description="Consultar dados. Use somente mes, semana, categorias, orcamento, metas ou extrato.")
        public String consultar(String assunto) {
            if (!Set.of("mes","semana","categorias","orcamento","metas","extrato").contains(assunto))
                throw new IllegalArgumentException();
            consulta = assunto;
            return assunto;
        }

        @Tool(description="Preparar lançamentos explícitos para revisão. tipo RECEITA ou DESPESA, valor positivo, descricao, categoria e data ISO.")
        public String preparar(List<NovaMovimentacao> itens) {
            this.itens = itens;
            return "revisar";
        }
    }

    boolean ativo() { return !modelo.isBlank(); }

    Ferramentas entender(String texto, LocalDate hoje) {
        if (modelo.isBlank()) return null;
        try {
            var alvo = new Ferramentas();
            var tools = ToolCallbacks.from(alvo);
            var schema = Arrays.stream(tools).map(t -> {
                var def = t.getToolDefinition();
                return Map.of("type", "function", "function", Map.of("name", def.name(),
                        "description", def.description(), "parameters", json.readTree(def.inputSchema())));
            }).toList();
            var body = Map.of("model", modelo, "stream", false, "options", Map.of("temperature", 0),
                    "tools", schema, "messages", List.of(Map.of("role","system","content",
                    "Hoje é " + hoje + ". Finanças em reais. Use uma ferramenta. Nunca invente valores. " +
                    "Não lance hipóteses, transferências próprias, faturas ou parcelas. Se ambíguo não chame ferramentas."),
                    Map.of("role", "user", "content", texto)));
            var request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(35)).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            return aplicar(texto, json.readTree(response.body()).path("message").path("tool_calls"), tools, alvo);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            // A exceção pode incluir o conteúdo da conversa.
        }
        return null;
    }

    Ferramentas aplicar(String texto, JsonNode calls, ToolCallback[] tools, Ferramentas alvo) {
        if (!calls.isArray() || calls.size() != 1) return null;
        var fn = calls.get(0).path("function");
        for (var tool : tools) {
            if (!tool.getToolDefinition().name().equals(fn.path("name").asString(""))) continue;
            tool.call(fn.path("arguments").toString());
            if (alvo.itens != null) {
                var valores = NUMERO.matcher(texto).results().map(m -> dinheiro(m.group())).sorted().toList();
                if (!valores.equals(alvo.itens.stream().map(i -> i.valor().setScale(2)).sorted().toList())) return null;
            }
            return alvo;
        }
        return null;
    }
}
