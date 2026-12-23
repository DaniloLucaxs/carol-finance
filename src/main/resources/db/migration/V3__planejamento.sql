CREATE TABLE orcamentos (
    usuario VARCHAR(40) REFERENCES usuarios(login),
    mes DATE NOT NULL,
    limite NUMERIC(15,2) NOT NULL CHECK (limite > 0),
    PRIMARY KEY (usuario, mes)
);
CREATE TABLE metas (
    id UUID PRIMARY KEY,
    usuario VARCHAR(40) NOT NULL REFERENCES usuarios(login),
    nome VARCHAR(100) NOT NULL,
    alvo NUMERIC(15,2) NOT NULL CHECK (alvo > 0),
    prazo DATE NOT NULL
);
CREATE INDEX idx_metas_usuario ON metas(usuario);
CREATE TABLE contribuicoes (
    meta UUID NOT NULL REFERENCES metas(id),
    chave UUID NOT NULL,
    valor NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    registrada_em TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    PRIMARY KEY (meta, chave)
);
