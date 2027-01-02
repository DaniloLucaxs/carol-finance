package com.carolfinance;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MigracaoTest {
    @Test
    void preservaHistoricoNaContaLocal() {
        var banco = new SingleConnectionDataSource("jdbc:h2:mem:legado;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "", true);
        Flyway.configure().dataSource(banco).target("1").load().migrate();
        var jdbc = new JdbcTemplate(banco);
        for (int valor : new int[]{3000, 35, 250, 120, 900}) {
            jdbc.update("""
                    insert into movimentacoes (descricao, tipo, valor, categoria, data)
                    values ('Exemplo', ?, ?, 'Teste', DATE '2026-12-17')
                    """, valor == 3000 ? "RECEITA" : "DESPESA", valor);
        }
        Flyway.configure().dataSource(banco).load().migrate();
        assertEquals(5, jdbc.queryForObject("select count(*) from movimentacoes where usuario='local'", Integer.class));
        assertEquals(1695, jdbc.queryForObject("""
                select sum(case when tipo='RECEITA' then valor else -valor end)
                from movimentacoes where usuario='local'
                """, Integer.class));
    }
}
