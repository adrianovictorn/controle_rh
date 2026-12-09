-- Schema inicial do controle de pagamento. Modelo documentado em docs/03-modelo-dados-arquitetura.md.
-- Colunas marcadas com PII contêm dados pessoais (LGPD).

create table usuario (
    id              bigint generated always as identity primary key,
    nome            varchar(120) not null,
    login           varchar(60)  not null,
    senha_hash      varchar(100) not null,
    perfil          varchar(20)  not null,
    ativo           boolean      not null default true,
    criado_em       timestamptz  not null default now(),
    ultimo_login_em timestamptz,
    constraint uk_usuario_login unique (login),
    constraint ck_usuario_perfil check (perfil in ('ADMIN', 'OPERADOR'))
);

create table centro_custo (
    id            bigint generated always as identity primary key,
    codigo        integer      not null,
    descricao     varchar(120) not null,
    ativo         boolean      not null default true,
    criado_em     timestamptz  not null default now(),
    atualizado_em timestamptz  not null default now(),
    constraint uk_centro_custo_codigo unique (codigo),
    constraint ck_centro_custo_codigo check (codigo > 0)
);

create table servidor (
    id              bigint generated always as identity primary key,
    -- Matrícula como no sistema de folha, sem zeros à esquerda (até 10 dígitos).
    matricula       varchar(10)  not null,
    -- Como o banco grava a matrícula: 6 últimos dígitos, com zeros à esquerda.
    -- Atenção: lpad() trunca strings maiores que o tamanho pedido, por isso a concatenação.
    matricula_banco char(6)      generated always as (right('000000' || matricula, 6)) stored,
    nome            varchar(120) not null,
    cpf             char(11),                 -- PII, opcional
    cargo           varchar(120),
    cargo_exercido  varchar(120),
    regime          varchar(60),
    centro_custo_id bigint       not null references centro_custo (id),
    ativo           boolean      not null default true,
    criado_em       timestamptz  not null default now(),
    atualizado_em   timestamptz  not null default now(),
    constraint uk_servidor_matricula unique (matricula),
    constraint uk_servidor_cpf unique (cpf),
    constraint ck_servidor_matricula check (matricula ~ '^[1-9][0-9]*$'),
    constraint ck_servidor_cpf check (cpf is null or cpf ~ '^[0-9]{11}$')
);
create index ix_servidor_matricula_banco on servidor (matricula_banco);
create index ix_servidor_centro_custo on servidor (centro_custo_id);

create table importacao (
    id               bigint generated always as identity primary key,
    tipo             varchar(20)   not null,
    status           varchar(20)   not null,
    nome_arquivo     varchar(255)  not null,
    hash_sha256      char(64)      not null,
    competencia      date          not null,
    data_credito     date,
    banco            char(3),
    codigo_empresa   varchar(10),
    total_registros  integer       not null default 0,
    valor_total      numeric(15,2) not null default 0,
    qtd_pagos        integer       not null default 0,
    qtd_rejeitados   integer       not null default 0,
    qtd_pendentes    integer       not null default 0,
    qtd_divergencias integer       not null default 0,
    mensagem_erro    text,
    usuario_id       bigint        references usuario (id),
    importado_em     timestamptz   not null default now(),
    constraint ck_importacao_tipo check (tipo in ('RETORNO_BANCARIO', 'RESUMO_FOLHA')),
    constraint ck_importacao_status check (status in ('CONCLUIDA', 'REJEITADA')),
    constraint ck_importacao_competencia check (extract(day from competencia) = 1)
);
-- O mesmo arquivo só pode ser importado com sucesso uma vez; tentativas rejeitadas ficam no histórico.
create unique index uk_importacao_hash_concluida on importacao (hash_sha256) where status = 'CONCLUIDA';
create index ix_importacao_competencia on importacao (competencia);
create index ix_importacao_usuario on importacao (usuario_id);

create table lancamento_folha (
    id              bigint generated always as identity primary key,
    importacao_id   bigint        not null references importacao (id),
    competencia     date          not null,
    numero_folha    integer       not null default 1,
    tipo_folha      varchar(30)   not null,
    servidor_id     bigint        not null references servidor (id),
    centro_custo_id bigint        not null references centro_custo (id),
    regime          varchar(60),
    provento        numeric(15,2) not null,
    desconto        numeric(15,2) not null,
    liquido         numeric(15,2) not null,
    constraint uk_lancamento_folha unique (competencia, tipo_folha, numero_folha, servidor_id),
    constraint ck_lancamento_competencia check (extract(day from competencia) = 1),
    constraint ck_lancamento_liquido check (liquido = provento - desconto)
);
create index ix_lancamento_importacao on lancamento_folha (importacao_id);
create index ix_lancamento_servidor on lancamento_folha (servidor_id);
create index ix_lancamento_centro_custo on lancamento_folha (centro_custo_id);

create table codigo_ocorrencia (
    banco      char(3)      not null,
    codigo     char(2)      not null,
    descricao  varchar(200) not null,
    resultado  varchar(12)  not null,
    confirmado boolean      not null default false,
    primary key (banco, codigo),
    constraint ck_codigo_ocorrencia_resultado check (resultado in ('PAGO', 'REJEITADO', 'PENDENTE'))
);

create table ocorrencia_retorno (
    id                 bigint generated always as identity primary key,
    importacao_id      bigint        not null references importacao (id),
    sequencial         integer       not null,
    matricula_banco    char(6)       not null,
    servidor_id        bigint        references servidor (id),
    nome_favorecido    varchar(38)   not null, -- PII
    agencia            char(5)       not null, -- PII
    razao_conta        char(5)       not null, -- PII
    conta              char(7)       not null, -- PII
    digito_conta       char(1)       not null, -- PII
    valor              numeric(15,2) not null,
    codigo_lancamento  char(3)       not null,
    codigos_ocorrencia char(8)       not null,
    resultado          varchar(12)   not null,
    constraint uk_ocorrencia_sequencial unique (importacao_id, sequencial),
    constraint ck_ocorrencia_resultado check (resultado in ('PAGO', 'REJEITADO', 'PENDENTE'))
);
create index ix_ocorrencia_matricula_banco on ocorrencia_retorno (matricula_banco);
create index ix_ocorrencia_servidor on ocorrencia_retorno (servidor_id);

create table conciliacao_item (
    id                    bigint generated always as identity primary key,
    competencia           date          not null,
    matricula_banco       char(6)       not null,
    servidor_id           bigint        references servidor (id),
    centro_custo_id       bigint        references centro_custo (id),
    lancamento_folha_id   bigint        references lancamento_folha (id),
    ocorrencia_retorno_id bigint        references ocorrencia_retorno (id),
    status                varchar(12)   not null,
    motivo                varchar(20),
    alerta_nome           boolean       not null default false,
    valor_previsto        numeric(15,2),
    valor_retorno         numeric(15,2),
    atualizado_em         timestamptz   not null default now(),
    constraint ck_conciliacao_status check (status in ('PAGO', 'REJEITADO', 'PENDENTE', 'DIVERGENTE')),
    constraint ck_conciliacao_motivo check (motivo is null or motivo in
        ('SEM_CADASTRO', 'SEM_RETORNO', 'FORA_DA_FOLHA', 'VALOR_DIVERGENTE', 'MATRICULA_AMBIGUA')),
    constraint ck_conciliacao_motivo_status check ((status = 'DIVERGENTE') = (motivo is not null)),
    constraint ck_conciliacao_competencia check (extract(day from competencia) = 1)
);
create index ix_conciliacao_filtro on conciliacao_item (competencia, status, centro_custo_id);
create index ix_conciliacao_servidor on conciliacao_item (servidor_id);
create index ix_conciliacao_centro_custo on conciliacao_item (centro_custo_id);
create index ix_conciliacao_lancamento on conciliacao_item (lancamento_folha_id);
create index ix_conciliacao_ocorrencia on conciliacao_item (ocorrencia_retorno_id);

create table auditoria (
    id            bigint generated always as identity primary key,
    usuario_id    bigint      references usuario (id),
    login         varchar(60),
    acao          varchar(40) not null,
    entidade      varchar(40),
    entidade_id   varchar(40),
    detalhe       jsonb,       -- nunca gravar PII aqui
    ip            varchar(45),
    registrado_em timestamptz not null default now()
);
create index ix_auditoria_usuario on auditoria (usuario_id);
create index ix_auditoria_registrado_em on auditoria (registrado_em);
