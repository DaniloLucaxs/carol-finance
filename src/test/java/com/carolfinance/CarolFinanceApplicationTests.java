package com.carolfinance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class CarolFinanceApplicationTests {
    private static final String API = "/api/movimentacoes";
    private static final String JSON = """
            {"descricao":"Exemplo","tipo":"%s","valor":%s,"categoria":"Teste","data":"2026-12-11"}
            """;

    @Autowired
    MockMvc mvc;

    @Test
    void registraEListaMaisRecentePrimeiro() throws Exception {
        for (String tipo : new String[]{"RECEITA", "DESPESA"}) {
            mvc.perform(post(API).contentType("application/json").content(JSON.formatted(tipo, "35.45")))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber());
        }
        mvc.perform(get(API)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("DESPESA"))
                .andExpect(jsonPath("$[0].valor").value(35.45))
                .andExpect(jsonPath("$[1].tipo").value("RECEITA"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.234", "null", "10000000000000"})
    void rejeitaValorInvalidoSemGravar(String valor) throws Exception {
        mvc.perform(post(API).contentType("application/json").content(JSON.formatted("DESPESA", valor)))
                .andExpect(status().isBadRequest());
        mvc.perform(get(API)).andExpect(jsonPath("$").isEmpty());
    }

    private void registrar(String tipo, String valor) throws Exception {
        mvc.perform(post(API).contentType("application/json").content(JSON.formatted(tipo, valor)))
                .andExpect(status().isCreated());
    }

    @Test
    void resumoVazio() throws Exception {
        mvc.perform(get(API + "/resumo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReceitas").value(0.0))
                .andExpect(jsonPath("$.totalDespesas").value(0.0))
                .andExpect(jsonPath("$.saldo").value(0.0))
                .andExpect(jsonPath("$.quantidadeMovimentacoes").value(0));
    }

    @Test
    void somaSalarioEQuatroDespesas() throws Exception {
        registrar("RECEITA", "3000.00");
        for (String valor : new String[]{"35.00", "250.00", "120.00", "900.00"}) {
            registrar("DESPESA", valor);
        }
        mvc.perform(get(API + "/resumo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReceitas").value(3000.0))
                .andExpect(jsonPath("$.totalDespesas").value(1305.0))
                .andExpect(jsonPath("$.saldo").value(1695.0))
                .andExpect(jsonPath("$.quantidadeMovimentacoes").value(5));
    }

    @Test
    void preservaCentavosNoSaldoNegativo() throws Exception {
        registrar("DESPESA", "0.10");
        registrar("DESPESA", "0.20");
        mvc.perform(get(API + "/resumo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").value(-0.30));
    }
}
