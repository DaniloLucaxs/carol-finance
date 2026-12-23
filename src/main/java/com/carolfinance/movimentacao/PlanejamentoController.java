package com.carolfinance.movimentacao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class PlanejamentoController {
    record Valor(@NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal valor) {}
    record NovaMeta(@NotBlank @Size(max = 100) String nome,
                    @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal alvo,
                    @NotNull LocalDate prazo) {}
    record Orcamento(YearMonth mes, BigDecimal limite, BigDecimal despesas, BigDecimal disponivel,
                     int diasRestantes, BigDecimal mediaDiaria) {}
    record Simulacao(BigDecimal disponivelAntes, BigDecimal compra, BigDecimal disponivelDepois,
                     boolean cabeNoOrcamento) {}
    record Meta(UUID id, String nome, BigDecimal alvo, LocalDate prazo, BigDecimal acumulado,
                BigDecimal restante, BigDecimal percentual, BigDecimal aporteMensal, String situacao) {}

    private final PlanejamentoService service;

    PlanejamentoController(PlanejamentoService service) {
        this.service = service;
    }

    @PutMapping("/orcamentos/{mes}")
    Orcamento definir(Principal conta, @PathVariable YearMonth mes, @Valid @RequestBody Valor entrada) {
        return service.definir(conta.getName(), mes, entrada.valor());
    }

    @GetMapping("/orcamentos/{mes}")
    Orcamento consultar(Principal conta, @PathVariable YearMonth mes) {
        return service.orcamento(conta.getName(), mes);
    }

    @GetMapping("/despesas/categorias/{mes}")
    Map<String, BigDecimal> categorias(Principal conta, @PathVariable YearMonth mes) {
        return service.categorias(conta.getName(), mes);
    }

    @PostMapping("/orcamentos/{mes}/simulacoes")
    Simulacao simular(Principal conta, @PathVariable YearMonth mes, @Valid @RequestBody Valor entrada) {
        return service.simular(conta.getName(), mes, entrada.valor());
    }

    @PostMapping("/metas")
    @ResponseStatus(HttpStatus.CREATED)
    Meta criar(Principal conta, @Valid @RequestBody NovaMeta entrada) {
        return service.criar(conta.getName(), entrada);
    }

    @GetMapping("/metas")
    List<Meta> listar(Principal conta) {
        return service.metas(conta.getName());
    }

    @GetMapping("/metas/{id}")
    Meta consultar(Principal conta, @PathVariable UUID id) {
        return service.meta(conta.getName(), id);
    }

    @PutMapping("/metas/{id}/contribuicoes/{chave}")
    Meta contribuir(Principal conta, @PathVariable UUID id, @PathVariable UUID chave,
                    @Valid @RequestBody Valor entrada) {
        return service.contribuir(conta.getName(), id, chave, entrada.valor());
    }
}
