-- Execute uma vez no schema LocaSport. Preserve os triggers existentes.
CREATE TABLE IF NOT EXISTS reserva_cancelamento (
    reserva_id BIGINT NOT NULL PRIMARY KEY,
    responsavel_id BIGINT NULL,
    data_hora DATETIME(6) NOT NULL,
    motivo VARCHAR(500) NOT NULL,
    origem VARCHAR(20) NOT NULL,
    direito_estorno BOOLEAN NOT NULL,
    valor_retido DECIMAL(12,2) NOT NULL DEFAULT 0,
    FOREIGN KEY (reserva_id) REFERENCES reserva(id),
    FOREIGN KEY (responsavel_id) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notificacao_cliente (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    reserva_id BIGINT NULL,
    chave_evento BIGINT NOT NULL DEFAULT 0,
    tipo VARCHAR(50) NOT NULL,
    titulo VARCHAR(120) NOT NULL,
    mensagem VARCHAR(1200) NOT NULL,
    data_criacao DATETIME(6) NOT NULL,
    lida BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE KEY uk_notificacao_reserva_evento (reserva_id, tipo, chave_evento),
    KEY ix_notificacao_usuario_data (usuario_id, data_criacao, id),
    KEY ix_notificacao_usuario_lida (usuario_id, lida),
    FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    FOREIGN KEY (reserva_id) REFERENCES reserva(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pagamento_operacao (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    pagamento_id BIGINT NOT NULL,
    operacao VARCHAR(20) NOT NULL,
    concluida BOOLEAN NOT NULL DEFAULT FALSE,
    tentativas INT NOT NULL DEFAULT 0,
    proxima_tentativa DATETIME(6) NOT NULL,
    ultimo_erro VARCHAR(100) NULL,
    UNIQUE KEY uk_pagamento_operacao (pagamento_id, operacao),
    KEY ix_operacao_fila (concluida, proxima_tentativa, id),
    FOREIGN KEY (pagamento_id) REFERENCES pagamento(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE reserva ADD COLUMN criada_em DATETIME(6) NULL,
    ADD COLUMN percentual_taxa_registrado DECIMAL(5,2) NULL,
    ADD COLUMN valor_taxa_registrado DECIMAL(10,2) NULL,
    ADD INDEX ix_reserva_quadra_data_inicio (quadra_id, data, hora_inicio);



ALTER TABLE log_quadra ADD COLUMN motivo VARCHAR(500) NULL;

ALTER TABLE pagamento ADD COLUMN aprovacao_simulada BOOLEAN NOT NULL DEFAULT FALSE;

-- A simulação existente registra a aprovação pela ação PagamentoAprovado.
-- Aprovações reais usam as ações PagamentoAprovadoMercadoPago*.
UPDATE pagamento p
SET p.aprovacao_simulada = TRUE
WHERE EXISTS (
    SELECT 1 FROM log_pagamento l
    WHERE l.pagamento_id = p.id AND l.acao = 'PagamentoAprovado'
) AND NOT EXISTS (
    SELECT 1 FROM log_pagamento l
    WHERE l.pagamento_id = p.id AND l.acao LIKE 'PagamentoAprovadoMercadoPago%'
);

INSERT INTO pagamento_status (descricao)
SELECT 'Estornado'
WHERE NOT EXISTS (SELECT 1 FROM pagamento_status WHERE LOWER(descricao) = 'estornado');

