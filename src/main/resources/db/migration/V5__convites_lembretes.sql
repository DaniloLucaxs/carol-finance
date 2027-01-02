ALTER TABLE metas ADD COLUMN parceiro VARCHAR(40) REFERENCES usuarios(login);
ALTER TABLE metas ADD COLUMN convidado VARCHAR(40) REFERENCES usuarios(login);
ALTER TABLE metas ADD COLUMN validade TIMESTAMP WITH TIME ZONE;
ALTER TABLE contribuicoes ADD COLUMN autor VARCHAR(40) REFERENCES usuarios(login);
UPDATE contribuicoes SET autor=(SELECT usuario FROM metas WHERE id=contribuicoes.meta);
ALTER TABLE contribuicoes ALTER COLUMN autor SET NOT NULL;
CREATE TABLE lembretes (
    usuario VARCHAR(40) PRIMARY KEY REFERENCES usuarios(login),
    dia INTEGER NOT NULL CHECK(dia BETWEEN 1 AND 7),
    hora INTEGER NOT NULL CHECK(hora BETWEEN 0 AND 23),
    ultimo DATE
);
