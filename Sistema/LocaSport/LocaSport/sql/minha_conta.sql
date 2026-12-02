-- MySQL 8.0.13+. Execute manualmente após revisar a consulta de duplicidades.
-- Se houver duplicidades, reconcilie as contas antes do ALTER. O índice não remove registros.
SELECT COUNT(*) AS total
FROM usuario
WHERE email IS NOT NULL
GROUP BY LOWER(email)
HAVING COUNT(*) > 1;

ALTER TABLE usuario
    ADD COLUMN endereco_cep VARCHAR(8) NULL,
    ADD COLUMN endereco_logradouro VARCHAR(150) NULL,
    ADD COLUMN endereco_numero VARCHAR(20) NULL,
    ADD COLUMN endereco_complemento VARCHAR(100) NULL,
    ADD COLUMN endereco_bairro VARCHAR(100) NULL,
    ADD COLUMN endereco_cidade VARCHAR(100) NULL,
    ADD COLUMN endereco_uf VARCHAR(2) NULL,
    ADD UNIQUE INDEX uk_usuario_email_normalizado ((LOWER(email)));
