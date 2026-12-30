package com.carolfinance.movimentacao;

import java.security.Principal;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
class RelatorioController {
    private final Relatorios relatorios;

    RelatorioController(Relatorios relatorios) { this.relatorios = relatorios; }

    @GetMapping("/api/relatorios/{janela}")
    Relatorios.Relatorio consultar(Principal conta, @PathVariable String janela,
            @RequestParam LocalDate fim, @RequestParam(defaultValue="") String busca) {
        return relatorios.gerar(conta.getName(),fim,janela,busca);
    }
}
