-- Senha definida por outra pessoa (ADMIN inicial, criação ou redefinição pelo ADMIN) precisa ser trocada
-- pelo próprio usuário antes de usar o sistema.
alter table usuario add column troca_senha_obrigatoria boolean not null default false;
