package com.carolfinance;

import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "CAROL_SENHA_LOCAL=ficticia-testes")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class PlanejamentoTest {
    @TestConfiguration
    static class DataFixa {
        @Bean @Primary
        Clock hoje() {
            return Clock.fixed(Instant.parse("2026-12-17T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    static final String MES = "/api/orcamentos/2026-12";
    static final String METAS = "/api/metas";

    MockHttpServletRequestBuilder local(MockHttpServletRequestBuilder req) {
        return req.with(httpBasic("local", "ficticia-testes")).header("X-Carol-API", "1")
                .contentType("application/json");
    }

    @Test
    void calculaMesSemMisturarReceitaOutroMesOuSimulacao() throws Exception {
        jdbc.update("""
                insert into movimentacoes(usuario,descricao,tipo,valor,categoria,data) values
                ('local','A','DESPESA',30,'Taxi','2026-12-01'),
                ('local','B','DESPESA',5,'taxi','2026-12-17'),
                ('local','C','RECEITA',3000,'Salario','2026-12-17'),
                ('local','D','DESPESA',20,'Taxi','2026-11-30')
                """);
        mvc.perform(local(put(MES)).content("{\"valor\":685}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.disponivel").value(650.0))
                .andExpect(jsonPath("$.diasRestantes").value(15))
                .andExpect(jsonPath("$.mediaDiaria").value(43.33));
        mvc.perform(local(get("/api/despesas/categorias/2026-12")))
                .andExpect(content().json("{\"taxi\":35}")).andExpect(jsonPath("$.Salario").doesNotExist());
        mvc.perform(local(post(MES + "/simulacoes")).content("{\"valor\":700}"))
                .andExpect(jsonPath("$.disponivelDepois").value(-50.0))
                .andExpect(jsonPath("$.cabeNoOrcamento").value(false));
        mvc.perform(local(get(MES))).andExpect(jsonPath("$.disponivel").value(650.0));
        mvc.perform(local(put(MES)).content("{\"valor\":30}"))
                .andExpect(jsonPath("$.disponivel").value(-5.0)).andExpect(jsonPath("$.mediaDiaria").value(0.0));
    }

    UUID criarMeta() throws Exception {
        mvc.perform(local(post(METAS)).content("""
                {"nome":"Viagem","alvo":1000,"prazo":"2027-10-01"}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.aporteMensal").value(90.91));
        return jdbc.queryForObject("select id from metas where usuario='local'", UUID.class);
    }

    @Test
    void aporteIdempotenteNaoGeraDespesa() throws Exception {
        String meta = METAS + "/" + criarMeta();
        String chave = meta + "/contribuicoes/" + UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            mvc.perform(local(put(chave)).content("{\"valor\":120}"))
                    .andExpect(jsonPath("$.percentual").value(12.0))
                    .andExpect(jsonPath("$.aporteMensal").value(80.0));
        }
        mvc.perform(local(put(chave)).content("{\"valor\":121}")).andExpect(status().isConflict());
        mvc.perform(local(put(meta + "/contribuicoes/" + UUID.randomUUID())).content("{\"valor\":880}"))
                .andExpect(jsonPath("$.situacao").value("ATINGIDA"));
        mvc.perform(local(get("/api/movimentacoes"))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void protegeMetasEOrcamentos() throws Exception {
        String meta = METAS + "/" + criarMeta();
        mvc.perform(local(put(MES)).content("{\"valor\":100}")).andExpect(status().isOk());
        mvc.perform(local(post("/api/usuarios")).content("""
                {"login":"outra","senha":"outra-ficticia"}
                """)).andExpect(status().isCreated());
        var outra = httpBasic("outra", "outra-ficticia");
        mvc.perform(get(MES).with(outra)).andExpect(status().isNotFound());
        mvc.perform(get(meta).with(outra)).andExpect(status().isNotFound());
        mvc.perform(get(METAS).with(outra)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put(meta + "/contribuicoes/" + UUID.randomUUID()).with(outra)
                .header("X-Carol-API", "1").contentType("application/json").content("{\"valor\":5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void validaLimitesEPrazos() throws Exception {
        mvc.perform(local(put(MES)).content("{\"valor\":0}")).andExpect(status().isBadRequest());
        mvc.perform(local(post(METAS)).content("""
                {"nome":"Teste","alvo":100,"prazo":"2026-12-16"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(local(put("/api/orcamentos/2026-11")).content("{\"valor\":100}"))
                .andExpect(jsonPath("$.diasRestantes").value(0));
        mvc.perform(local(put("/api/orcamentos/2028-02")).content("{\"valor\":100}"))
                .andExpect(jsonPath("$.diasRestantes").value(29));
    }
}
