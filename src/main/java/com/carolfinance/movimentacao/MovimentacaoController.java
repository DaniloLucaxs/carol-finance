package com.carolfinance.movimentacao;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/movimentacoes")
class MovimentacaoController {
    private final MovimentacaoService service;

    MovimentacaoController(MovimentacaoService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MovimentacaoResposta registrar(@Valid @RequestBody NovaMovimentacao entrada) {
        return service.registrar(entrada);
    }

    @GetMapping
    List<MovimentacaoResposta> listar() {
        return service.listar();
    }

    @GetMapping("/resumo")
    ResumoFinanceiro resumir() {
        return service.resumir();
    }
}
