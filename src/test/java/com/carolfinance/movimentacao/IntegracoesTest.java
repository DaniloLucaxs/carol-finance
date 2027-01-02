package com.carolfinance.movimentacao;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"CAROL_MODELO=", "CAROL_SENHA_LOCAL=ficticia-testes"})
@ActiveProfiles("test")
class IntegracoesTest {
    @Autowired Conversa conversa;
    @Autowired ObjectMapper json;
    HttpServer mock;
    URI base;

    @BeforeEach void iniciar() throws Exception {
        mock = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        base = URI.create("http://127.0.0.1:"+mock.getAddress().getPort()+"/");
    }
    @AfterEach void parar() { mock.stop(0); }

    @Test void protocoloOllama() {
        var fila = new LinkedBlockingQueue<JsonNode>();
        mock.createContext("/api/chat", req -> {
            var pedido = json.readTree(req.getRequestBody());
            fila.add(pedido);
            var bytes = pedido.has("format") ? json.writeValueAsBytes(java.util.Map.of("message",
                    java.util.Map.of("content",json.writeValueAsString(java.util.Map.of("assunto","mes"))))) : """
                    {"message":{"tool_calls":[{"function":{"name":"consultar","arguments":{"assunto":"mes"}}}]}}
                    """.getBytes(StandardCharsets.UTF_8);
            req.sendResponseHeaders(200,bytes.length);
            req.getResponseBody().write(bytes);
            req.close();
        });
        mock.start();
        var ia = new Interpretador(json,"teste",base.resolve("api/chat"));
        assertEquals("mes",ia.entender("Quanto sobrou?",LocalDate.now()).consulta);
        assertTrue(fila.remove().has("format"));
        assertEquals("mes",ia.entender("Saldo em 2026?",LocalDate.now()).consulta);
        assertEquals(2,fila.remove().get("tools").size());
        mock.stop(0);
        assertNull(ia.entender("Quanto sobrou?",LocalDate.now()));
    }

    @Test void pollEntregaMenuEAvancaOffset() throws Exception {
        var respostas = new LinkedBlockingQueue<JsonNode>();
        var offsets = new LinkedBlockingQueue<Long>();
        var contador = new AtomicInteger();
        mock.createContext("/", req -> {
            var body = json.readTree(req.getRequestBody());
            String result = "true";
            if (req.getRequestURI().getPath().equals("/getUpdates")) {
                offsets.add(body.get("offset").asLong());
                result = contador.incrementAndGet()==1 ? """
                        [{"update_id":123,"message":{"chat":{"id":99,"type":"private"},"from":{"id":99},"text":"/start"}}]
                        """ : "[]";
            } else respostas.add(body);
            var bytes = ("{\"ok\":true,\"result\":"+result+"}").getBytes(StandardCharsets.UTF_8);
            req.sendResponseHeaders(200,bytes.length);
            req.getResponseBody().write(bytes);
            req.close();
        });
        mock.start();
        var cliente = new Telegram(conversa,json,"1234:teste","99=local") {
            @Override URI endpoint(String metodo) { return base.resolve(metodo); }
        };
        cliente.iniciar();
        try {
            var resposta = respostas.poll(5,TimeUnit.SECONDS);
            assertNotNull(resposta);
            assertEquals(99,resposta.get("chat_id").asLong());
            assertTrue(resposta.at("/reply_markup/inline_keyboard").isArray());
            assertEquals(0L,offsets.remove());
            assertEquals(124L,offsets.poll(5,TimeUnit.SECONDS));
        } finally { cliente.encerrar(); }
    }
}
