-- Códigos de ocorrência do retorno Bradesco (crédito em conta).
-- Somente "00" foi confirmado pelos arquivos reais. Os demais códigos entram pela tela de ADMIN
-- quando o manual do banco for obtido; código ausente desta tabela é tratado como PENDENTE.
insert into codigo_ocorrencia (banco, codigo, descricao, resultado, confirmado)
values ('237', '00', 'Crédito efetuado / sem rejeição', 'PAGO', true);
