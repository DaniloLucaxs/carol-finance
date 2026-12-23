CREATE TABLE usuarios (
    login VARCHAR(40) PRIMARY KEY,
    senha_hash VARCHAR(255)
);
INSERT INTO usuarios (login) VALUES ('local');
ALTER TABLE movimentacoes ADD COLUMN usuario VARCHAR(40) DEFAULT 'local' NOT NULL;
ALTER TABLE movimentacoes ALTER COLUMN usuario DROP DEFAULT;
ALTER TABLE movimentacoes ADD CONSTRAINT fk_usuario FOREIGN KEY (usuario) REFERENCES usuarios(login);
CREATE INDEX idx_mov_usuario_data ON movimentacoes(usuario, data);
