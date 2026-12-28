CREATE TABLE telegram_eventos (
    bot BIGINT NOT NULL,
    evento BIGINT NOT NULL,
    recebido TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    PRIMARY KEY (bot, evento)
);
CREATE TABLE telegram_pendencias (
    bot BIGINT NOT NULL,
    remetente BIGINT NOT NULL,
    usuario VARCHAR(40) NOT NULL REFERENCES usuarios(login),
    chave UUID NOT NULL,
    proposta TEXT NOT NULL,
    expira TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (bot, remetente)
);
CREATE TABLE telegram_contexto (
    bot BIGINT NOT NULL,
    remetente BIGINT NOT NULL,
    usuario VARCHAR(40) NOT NULL REFERENCES usuarios(login),
    modo VARCHAR(20) NOT NULL,
    expira TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (bot, remetente)
);
CREATE TABLE telegram_reversoes (
    chave UUID PRIMARY KEY,
    bot BIGINT NOT NULL,
    remetente BIGINT NOT NULL,
    usuario VARCHAR(40) NOT NULL REFERENCES usuarios(login),
    registros TEXT NOT NULL,
    expira TIMESTAMP WITH TIME ZONE NOT NULL
);
