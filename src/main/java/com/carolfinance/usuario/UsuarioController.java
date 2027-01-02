package com.carolfinance.usuario;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class UsuarioController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    UsuarioController(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    record Cadastro(String login, String senha) {
        @Override public String toString() { return "Cadastro protegido"; }
    }

    @PostMapping("/api/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    void cadastrar(@RequestBody Cadastro dados) {
        if (dados.login() == null || !dados.login().matches("[a-z0-9_]{3,40}")
                || dados.senha() == null || dados.senha().isBlank()
                || dados.senha().length() < 12 || dados.senha().length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            jdbc.update("INSERT INTO usuarios(login, senha_hash) VALUES (?, ?)",
                    dados.login(), encoder.encode(dados.senha()));
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }
}
