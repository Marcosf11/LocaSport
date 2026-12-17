-- Aplicar com as escritas em usuario suspensas. DDL de trigger tem commit implícito.

DROP TRIGGER IF EXISTS trg_usuario_insert;
CREATE TRIGGER trg_usuario_insert
AFTER INSERT ON usuario
FOR EACH ROW
INSERT INTO auditoria_bd (tabela, operacao, registro_id, dados_anteriores, dados_novos, usuario_bd)
VALUES ('usuario', 'INSERT', NEW.id,
    NULL,
    JSON_OBJECT(
        'id', NEW.id, 'email', NEW.email, 'nome', NEW.nome,
        'perfil', NEW.perfil, 'status_id', NEW.status_id
    ), CURRENT_USER());

DROP TRIGGER IF EXISTS trg_usuario_update;
CREATE TRIGGER trg_usuario_update
AFTER UPDATE ON usuario
FOR EACH ROW
INSERT INTO auditoria_bd (tabela, operacao, registro_id, dados_anteriores, dados_novos, usuario_bd)
VALUES ('usuario', 'UPDATE', NEW.id,
    JSON_OBJECT(
        'id', OLD.id, 'email', OLD.email, 'nome', OLD.nome,
        'perfil', OLD.perfil, 'status_id', OLD.status_id
    ),
    JSON_OBJECT(
        'id', NEW.id, 'email', NEW.email, 'nome', NEW.nome,
        'perfil', NEW.perfil, 'status_id', NEW.status_id
    ), CURRENT_USER());

DROP TRIGGER IF EXISTS trg_usuario_delete;
CREATE TRIGGER trg_usuario_delete
AFTER DELETE ON usuario
FOR EACH ROW
INSERT INTO auditoria_bd (tabela, operacao, registro_id, dados_anteriores, dados_novos, usuario_bd)
VALUES ('usuario', 'DELETE', OLD.id,
    JSON_OBJECT(
        'id', OLD.id, 'email', OLD.email, 'nome', OLD.nome,
        'perfil', OLD.perfil, 'status_id', OLD.status_id
    ),
    NULL, CURRENT_USER());
