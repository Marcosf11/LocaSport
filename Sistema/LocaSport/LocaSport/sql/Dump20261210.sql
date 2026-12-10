-- MySQL dump 10.13  Distrib 8.0.46, for Win64 (x86_64)
--
-- Host: locasport-mysql.mysql.database.azure.com    Database: locasport
-- ------------------------------------------------------
-- Server version	8.4.9-azure

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `arena`
--

DROP TABLE IF EXISTS `arena`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `arena` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cnpj` varchar(255) DEFAULT NULL,
  `descricao` varchar(1000) DEFAULT NULL,
  `endereco` varchar(255) DEFAULT NULL,
  `nome` varchar(255) DEFAULT NULL,
  `telefone` varchar(255) DEFAULT NULL,
  `status_id` bigint DEFAULT NULL,
  `percentual_taxa_reserva` decimal(5,2) NOT NULL,
  `administrador_id` bigint DEFAULT NULL,
  `latitude` decimal(10,7) DEFAULT NULL,
  `longitude` decimal(10,7) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK963norb7kx0qtdr15n5a2grws` (`cnpj`),
  KEY `FKd4u2mjph5whbthveqnqbkmkaf` (`status_id`),
  KEY `FKoluxc2oddeydc5cvfr7026wcg` (`administrador_id`),
  CONSTRAINT `FKd4u2mjph5whbthveqnqbkmkaf` FOREIGN KEY (`status_id`) REFERENCES `arena_status` (`id`),
  CONSTRAINT `FKoluxc2oddeydc5cvfr7026wcg` FOREIGN KEY (`administrador_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `arena_status`
--

DROP TABLE IF EXISTS `arena_status`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `arena_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `auditoria_bd`
--

DROP TABLE IF EXISTS `auditoria_bd`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `auditoria_bd` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tabela` varchar(100) NOT NULL,
  `operacao` varchar(10) NOT NULL,
  `registro_id` varchar(100) DEFAULT NULL,
  `dados_anteriores` json DEFAULT NULL,
  `dados_novos` json DEFAULT NULL,
  `data_evento` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `usuario_bd` varchar(288) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=514 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `avaliacao`
--

DROP TABLE IF EXISTS `avaliacao`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `avaliacao` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comentario` varchar(255) DEFAULT NULL,
  `data` date DEFAULT NULL,
  `nota` double NOT NULL,
  `quadra_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKkpj1hm96arduyk8m5jry7ipyl` (`quadra_id`),
  KEY `FK7mvxm3fcdu2lbe4dp1519buxt` (`usuario_id`),
  CONSTRAINT `FK7mvxm3fcdu2lbe4dp1519buxt` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKkpj1hm96arduyk8m5jry7ipyl` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `bloqueio_quadra`
--

DROP TABLE IF EXISTS `bloqueio_quadra`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `bloqueio_quadra` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `data` date NOT NULL,
  `fl_ativo` bit(1) NOT NULL,
  `hora_fim` time NOT NULL,
  `hora_inicio` time NOT NULL,
  `motivo` varchar(255) NOT NULL,
  `quadra_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKb32mbg83kjawxv0u7d4sbgerv` (`quadra_id`),
  CONSTRAINT `FKb32mbg83kjawxv0u7d4sbgerv` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `disponibilidade`
--

DROP TABLE IF EXISTS `disponibilidade`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `disponibilidade` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `dia_semana` varchar(255) DEFAULT NULL,
  `hora_fim` time DEFAULT NULL,
  `hora_inicio` time DEFAULT NULL,
  `disponivel` bit(1) NOT NULL,
  `quadra_id` bigint DEFAULT NULL,
  `fl_ativo` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKnn7p8hvmvjr6k1mom3w117kie` (`quadra_id`),
  CONSTRAINT `FKnn7p8hvmvjr6k1mom3w117kie` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=62 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `favorito`
--

DROP TABLE IF EXISTS `favorito`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `favorito` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `usuario_id` bigint NOT NULL,
  `quadra_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_favorito_usuario_quadra` (`usuario_id`,`quadra_id`),
  UNIQUE KEY `UKj50sq3i6v7x89yrwn8qgugd01` (`usuario_id`,`quadra_id`),
  KEY `idx_favorito_quadra` (`quadra_id`),
  CONSTRAINT `fk_favorito_quadra` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_favorito_usuario` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_arena`
--

DROP TABLE IF EXISTS `log_arena`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_arena` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `arena_id` bigint DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK21cr5u8o5u7fgot8xelev50yv` (`usuario_id`),
  KEY `FKknguub3btosp6flpswmis1cbh` (`arena_id`),
  CONSTRAINT `FK21cr5u8o5u7fgot8xelev50yv` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKknguub3btosp6flpswmis1cbh` FOREIGN KEY (`arena_id`) REFERENCES `arena` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_disponibilidade`
--

DROP TABLE IF EXISTS `log_disponibilidade`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_disponibilidade` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `disponibilidade_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKhc5at1refasxf3oyvu1bkba1l` (`disponibilidade_id`),
  KEY `FK41cdh5a68q3kjv754q9df9q2s` (`usuario_id`),
  CONSTRAINT `FK41cdh5a68q3kjv754q9df9q2s` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKhc5at1refasxf3oyvu1bkba1l` FOREIGN KEY (`disponibilidade_id`) REFERENCES `disponibilidade` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=65 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_pagamento`
--

DROP TABLE IF EXISTS `log_pagamento`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_pagamento` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `pagamento_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKrle57ct0fbgirn3f3d7yypu93` (`pagamento_id`),
  KEY `FKixbdaxb5we2op2ibp8yrc5ggm` (`usuario_id`),
  CONSTRAINT `FKixbdaxb5we2op2ibp8yrc5ggm` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKrle57ct0fbgirn3f3d7yypu93` FOREIGN KEY (`pagamento_id`) REFERENCES `pagamento` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=105 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_quadra`
--

DROP TABLE IF EXISTS `log_quadra`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_quadra` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `quadra_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `descricao_quadra_registro` varchar(255) DEFAULT NULL,
  `quadra_id_registro` bigint DEFAULT NULL,
  `motivo` varchar(500) DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKkvtva3w3602ocpb7b5abd2ybj` (`quadra_id`),
  KEY `FKqfitjjvrokpvv8lolbe6fjist` (`usuario_id`),
  CONSTRAINT `FKkvtva3w3602ocpb7b5abd2ybj` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`),
  CONSTRAINT `FKqfitjjvrokpvv8lolbe6fjist` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=59 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_reserva`
--

DROP TABLE IF EXISTS `log_reserva`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_reserva` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `reserva_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKaqc1b8awmxawyvq1c800g53s3` (`reserva_id`),
  KEY `FKt6teq7q4x84fn26uj5ebqtskr` (`usuario_id`),
  CONSTRAINT `FKaqc1b8awmxawyvq1c800g53s3` FOREIGN KEY (`reserva_id`) REFERENCES `reserva` (`id`),
  CONSTRAINT `FKt6teq7q4x84fn26uj5ebqtskr` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=74 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_tarifa`
--

DROP TABLE IF EXISTS `log_tarifa`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_tarifa` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `tarifa_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK3dc2yo4bbnkk9l0o33yoym41g` (`tarifa_id`),
  KEY `FKr43wyhq2ncy76imu0iaf8bogt` (`usuario_id`),
  CONSTRAINT `FK3dc2yo4bbnkk9l0o33yoym41g` FOREIGN KEY (`tarifa_id`) REFERENCES `tarifa` (`id`),
  CONSTRAINT `FKr43wyhq2ncy76imu0iaf8bogt` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=60 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `log_usuario`
--

DROP TABLE IF EXISTS `log_usuario`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `log_usuario` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `acao` varchar(255) DEFAULT NULL,
  `data_hora` datetime(6) DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `usuario_id_origem` bigint DEFAULT NULL,
  `nome_usuario` varchar(255) DEFAULT NULL,
  `email_usuario` varchar(255) DEFAULT NULL,
  `descricao` varchar(255) DEFAULT NULL,
  `estado_anterior` varchar(120) DEFAULT NULL,
  `estado_posterior` varchar(120) DEFAULT NULL,
  `origem` varchar(40) DEFAULT NULL,
  `resultado` varchar(40) DEFAULT NULL,
  `detalhes` json DEFAULT NULL,
  `nome_responsavel` varchar(255) DEFAULT NULL,
  `perfil_responsavel` varchar(40) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKnbren4uaidc5wcpi3xmjvqy3a` (`usuario_id`),
  KEY `FKjcs7rm7l8vk1ujl5jgya6r96n` (`usuario_id_origem`),
  CONSTRAINT `FKjcs7rm7l8vk1ujl5jgya6r96n` FOREIGN KEY (`usuario_id_origem`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKnbren4uaidc5wcpi3xmjvqy3a` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=32 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `modalidade`
--

DROP TABLE IF EXISTS `modalidade`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `modalidade` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  `fl_ativo` bit(1) NOT NULL,
  `nome` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `notificacao_cliente`
--

DROP TABLE IF EXISTS `notificacao_cliente`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `notificacao_cliente` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `chave_evento` bigint NOT NULL,
  `data_criacao` datetime(6) NOT NULL,
  `lida` tinyint(1) NOT NULL DEFAULT '0',
  `mensagem` varchar(1200) NOT NULL,
  `tipo` varchar(50) NOT NULL,
  `titulo` varchar(120) NOT NULL,
  `reserva_id` bigint DEFAULT NULL,
  `usuario_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notificacao_reserva_evento` (`reserva_id`,`tipo`,`chave_evento`),
  KEY `ix_notificacao_usuario_data` (`usuario_id`,`data_criacao`,`id`),
  KEY `ix_notificacao_usuario_lida` (`usuario_id`,`lida`),
  CONSTRAINT `FKd84g00q9obcmj40d082qvr78g` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKogm2tywvi62jl1r1gvd218tot` FOREIGN KEY (`reserva_id`) REFERENCES `reserva` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=18 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `pagamento`
--

DROP TABLE IF EXISTS `pagamento`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pagamento` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `data_estorno` datetime(6) DEFAULT NULL,
  `data_pagamento` date DEFAULT NULL,
  `valor` decimal(38,2) DEFAULT NULL,
  `reserva_id` bigint DEFAULT NULL,
  `status_id` bigint DEFAULT NULL,
  `data_confirmacao` datetime(6) DEFAULT NULL,
  `data_criacao` datetime(6) DEFAULT NULL,
  `metodo_pagamento` varchar(255) DEFAULT NULL,
  `percentual_taxa` decimal(5,2) NOT NULL,
  `valor_restante` decimal(10,2) NOT NULL,
  `valor_taxa` decimal(10,2) NOT NULL,
  `valor_total` decimal(10,2) NOT NULL,
  `data_expiracao` datetime(6) DEFAULT NULL,
  `mercado_pago_order_id` varchar(255) DEFAULT NULL,
  `mercado_pago_payment_id` varchar(255) DEFAULT NULL,
  `qr_code_base64` text,
  `qr_code_pix` text,
  `checkout_cartao_url` varchar(2048) DEFAULT NULL,
  `aprovacao_simulada` bit(1) NOT NULL,
  `mercado_pago_checkout_pro` tinyint(1) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKf0keep0y6vkmjlwhhnsaggov0` (`mercado_pago_order_id`),
  KEY `FK1solgom1n0mmdkesa8k4y3d8r` (`reserva_id`),
  KEY `FKqlb44jwrxytwetq35rx3ro1bu` (`status_id`),
  CONSTRAINT `FK1solgom1n0mmdkesa8k4y3d8r` FOREIGN KEY (`reserva_id`) REFERENCES `reserva` (`id`),
  CONSTRAINT `FKqlb44jwrxytwetq35rx3ro1bu` FOREIGN KEY (`status_id`) REFERENCES `pagamento_status` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=42 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `pagamento_operacao`
--

DROP TABLE IF EXISTS `pagamento_operacao`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pagamento_operacao` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `pagamento_id` bigint NOT NULL,
  `operacao` varchar(20) NOT NULL,
  `concluida` tinyint(1) NOT NULL DEFAULT '0',
  `tentativas` int NOT NULL DEFAULT '0',
  `proxima_tentativa` datetime(6) NOT NULL,
  `ultimo_erro` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pagamento_operacao` (`pagamento_id`,`operacao`),
  KEY `ix_operacao_fila` (`concluida`,`proxima_tentativa`,`id`),
  CONSTRAINT `pagamento_operacao_ibfk_1` FOREIGN KEY (`pagamento_id`) REFERENCES `pagamento` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `pagamento_status`
--

DROP TABLE IF EXISTS `pagamento_status`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pagamento_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `pj`
--

DROP TABLE IF EXISTS `pj`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pj` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cnpj` varchar(255) DEFAULT NULL,
  `razao_social` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKgt0emlyc1k601agpm4xb19ptk` (`cnpj`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `quadra`
--

DROP TABLE IF EXISTS `quadra`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `quadra` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  `arena_id` bigint DEFAULT NULL,
  `status_id` bigint DEFAULT NULL,
  `foto_url` varchar(255) DEFAULT NULL,
  `percentual_taxa_reserva` decimal(5,2) DEFAULT NULL,
  `modalidade` varchar(80) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKrncoh3las2rg3f8pgrdjyewi0` (`arena_id`),
  KEY `FKtgqsinxexy2krhru69dfnab8e` (`status_id`),
  CONSTRAINT `FKrncoh3las2rg3f8pgrdjyewi0` FOREIGN KEY (`arena_id`) REFERENCES `arena` (`id`),
  CONSTRAINT `FKtgqsinxexy2krhru69dfnab8e` FOREIGN KEY (`status_id`) REFERENCES `quadra_status` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=18 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `quadra_status`
--

DROP TABLE IF EXISTS `quadra_status`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `quadra_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `reserva`
--

DROP TABLE IF EXISTS `reserva`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `reserva` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `data_criacao` date DEFAULT NULL,
  `hora_fim` time DEFAULT NULL,
  `hora_inicio` time DEFAULT NULL,
  `status_pagamento` bit(1) NOT NULL,
  `data` date DEFAULT NULL,
  `taxa_cancelamento` decimal(38,2) DEFAULT NULL,
  `valor` decimal(38,2) DEFAULT NULL,
  `quadra_id` bigint DEFAULT NULL,
  `status_id` bigint DEFAULT NULL,
  `usuario_id` bigint DEFAULT NULL,
  `data_expiracao` datetime(6) DEFAULT NULL,
  `criada_em` datetime(6) DEFAULT NULL,
  `percentual_taxa_registrado` decimal(38,2) DEFAULT NULL,
  `valor_taxa_registrado` decimal(38,2) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK6gskgkv0xju3aut5dpqoajo1c` (`quadra_id`),
  KEY `FKsxblyfteabq0c3didvfykqhf4` (`status_id`),
  KEY `FKiad9w96t12u3ms2ul93l97mel` (`usuario_id`),
  CONSTRAINT `FK6gskgkv0xju3aut5dpqoajo1c` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`),
  CONSTRAINT `FKiad9w96t12u3ms2ul93l97mel` FOREIGN KEY (`usuario_id`) REFERENCES `usuario` (`id`),
  CONSTRAINT `FKsxblyfteabq0c3didvfykqhf4` FOREIGN KEY (`status_id`) REFERENCES `reserva_status` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=44 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `reserva_cancelamento`
--

DROP TABLE IF EXISTS `reserva_cancelamento`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `reserva_cancelamento` (
  `reserva_id` bigint NOT NULL,
  `responsavel_id` bigint DEFAULT NULL,
  `data_hora` datetime(6) NOT NULL,
  `motivo` varchar(500) NOT NULL,
  `origem` varchar(20) NOT NULL,
  `direito_estorno` tinyint(1) NOT NULL,
  `valor_retido` decimal(12,2) NOT NULL DEFAULT '0.00',
  PRIMARY KEY (`reserva_id`),
  KEY `responsavel_id` (`responsavel_id`),
  CONSTRAINT `reserva_cancelamento_ibfk_1` FOREIGN KEY (`reserva_id`) REFERENCES `reserva` (`id`),
  CONSTRAINT `reserva_cancelamento_ibfk_2` FOREIGN KEY (`responsavel_id`) REFERENCES `usuario` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `reserva_status`
--

DROP TABLE IF EXISTS `reserva_status`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `reserva_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `tarifa`
--

DROP TABLE IF EXISTS `tarifa`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tarifa` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `dia_semana` varchar(255) DEFAULT NULL,
  `hora_fim` time DEFAULT NULL,
  `hora_inicio` time DEFAULT NULL,
  `valor` decimal(38,2) DEFAULT NULL,
  `quadra_id` bigint DEFAULT NULL,
  `fl_ativo` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKi934589h4lh4kx9n1qr1j1umg` (`quadra_id`),
  CONSTRAINT `FKi934589h4lh4kx9n1qr1j1umg` FOREIGN KEY (`quadra_id`) REFERENCES `quadra` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=59 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `usuario`
--

DROP TABLE IF EXISTS `usuario`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `usuario` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cpf` varchar(100) DEFAULT NULL,
  `email` varchar(255) NOT NULL,
  `nome` varchar(255) DEFAULT NULL,
  `perfil` varchar(255) DEFAULT NULL,
  `senha` varchar(255) DEFAULT NULL,
  `status_id` bigint DEFAULT NULL,
  `cpf_indice` varchar(64) DEFAULT NULL,
  `email_usuario` varchar(255) DEFAULT NULL,
  `nome_usuario` varchar(255) DEFAULT NULL,
  `bloqueado_ate` datetime(6) DEFAULT NULL,
  `tentativas_login` int NOT NULL,
  `telefone` varchar(255) DEFAULT NULL,
  `janela_troca_senha_ate` datetime(6) DEFAULT NULL,
  `tentativas_troca_senha` int DEFAULT NULL,
  `versao_sessao` bigint DEFAULT NULL,
  `endereco_bairro` varchar(100) DEFAULT NULL,
  `endereco_cep` varchar(8) DEFAULT NULL,
  `endereco_cidade` varchar(100) DEFAULT NULL,
  `endereco_complemento` varchar(100) DEFAULT NULL,
  `endereco_logradouro` varchar(150) DEFAULT NULL,
  `endereco_numero` varchar(20) DEFAULT NULL,
  `endereco_uf` varchar(2) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_usuario_email` (`email`),
  UNIQUE KEY `UK692bsnqxa8m9fmx7m1yc6hsui` (`cpf`),
  UNIQUE KEY `UKnrhffm4jdxkia31y8dc5ll909` (`cpf_indice`),
  KEY `FKr6qfmnqojhdmppyfdnhbgmyc4` (`status_id`),
  CONSTRAINT `FKr6qfmnqojhdmppyfdnhbgmyc4` FOREIGN KEY (`status_id`) REFERENCES `usuario_status` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=32 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `usuario_status`
--

DROP TABLE IF EXISTS `usuario_status`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `usuario_status` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `descricao` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `webhook_mercado_pago`
--

DROP TABLE IF EXISTS `webhook_mercado_pago`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `webhook_mercado_pago` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `notificacao_id` varchar(120) NOT NULL,
  `order_id` varchar(120) NOT NULL,
  `recebida_em` datetime(6) NOT NULL,
  `tipo` varchar(50) NOT NULL,
  `canal` varchar(10) DEFAULT NULL,
  `estado_processamento` varchar(16) NOT NULL DEFAULT 'CONCLUIDO',
  `tentativas` int NOT NULL DEFAULT '0',
  `disponivel_em` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_webhook_mp_notificacao` (`notificacao_id`),
  KEY `idx_webhook_mp_processamento` (`estado_processamento`,`disponivel_em`,`id`)
) ENGINE=InnoDB AUTO_INCREMENT=60 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-12-10 11:44:01
