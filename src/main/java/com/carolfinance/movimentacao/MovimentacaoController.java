package com.carolfinance.movimentacao;

import jakarta.validation.Valid;
import java.security.Principal;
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
    MovimentacaoResposta registrar(Principal conta, @Valid @RequestBody NovaMovimentacao entrada) {
        return service.registrar(conta.getName(), entrada);
    }

    @GetMapping
    List<MovimentacaoResposta> listar(Principal conta, @ModelAttribute Filtro filtro) {
        return service.listar(conta.getName(), filtro);
    }

    @GetMapping("/resumo")
    ResumoFinanceiro resumir(Principal conta, @ModelAttribute Filtro filtro) {
        return service.resumir(conta.getName(), filtro);
    }

    @GetMapping("/{id}")
    MovimentacaoResposta consultar(Principal conta, @PathVariable long id) {
        return service.consultar(conta.getName(), id);
    }

    @PutMapping("/{id}")
    MovimentacaoResposta editar(Principal conta, @PathVariable long id,
                                 @Valid @RequestBody NovaMovimentacao entrada) {
        return service.editar(conta.getName(), id, entrada);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(Principal conta, @PathVariable long id) {
        service.excluir(conta.getName(), id);
    }
}
