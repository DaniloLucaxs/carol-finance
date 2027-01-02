CREATE TABLE preferencias (
    usuario VARCHAR(40) REFERENCES usuarios(login),
    categoria VARCHAR(60) NOT NULL,
    prioridade VARCHAR(20) NOT NULL,
    PRIMARY KEY (usuario,categoria)
);
