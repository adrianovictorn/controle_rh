-- Tokens emitidos antes desta data deixam de valer (troca ou redefinição de senha).
alter table usuario add column credenciais_alteradas_em timestamptz;

-- Contagem de falhas de login por janela de tempo (bloqueio por força bruta).
create index ix_auditoria_login_acao on auditoria (login, acao, registrado_em);
