-- Criar todos os índices antes de substituir os índices de apoio das FKs.
CREATE INDEX ix_r_qdh ON reserva (quadra_id, data, hora_inicio);
CREATE INDEX ix_lr_ra ON log_reserva (reserva_id, acao);
CREATE INDEX ix_lp_ap ON log_pagamento (acao, pagamento_id);

-- Os dois primeiros compostos começam pela coluna da respectiva FK.
-- Em log_pagamento, manter o índice simples porque pagamento_id vem em segundo.
DROP INDEX FK6gskgkv0xju3aut5dpqoajo1c ON reserva;
DROP INDEX FKaqc1b8awmxawyvq1c800g53s3 ON log_reserva;
