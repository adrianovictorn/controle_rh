-- Regime do resumo da folha (ex.: "2 - Cargo Efetivo", "14 - Efetivo Professores"). A folha de um mês vem em
-- vários resumos, um por regime: a ausência de um servidor só é notada comparando resumos do mesmo regime.
alter table importacao add column regime varchar(60);

-- Importação excluída pelo ADMIN: os lançamentos/créditos dela são apagados, a linha fica no histórico.
alter table importacao add column excluida_em timestamptz;
alter table importacao add column excluida_por bigint references usuario (id);
alter table importacao drop constraint ck_importacao_status;
alter table importacao add constraint ck_importacao_status check (status in ('CONCLUIDA', 'REJEITADA', 'EXCLUIDA'));
alter table importacao add constraint ck_importacao_exclusao
    check ((status = 'EXCLUIDA') = (excluida_em is not null));

-- Desligamento confirmado pelo ADMIN: primeira competência em que o servidor não faz mais parte da folha.
alter table servidor add column desligado_em date;
-- "Manter ativo": a ausência nesta competência (ou antes) já foi vista e não é mais sinalizada.
alter table servidor add column ausencia_ignorada_ate date;
alter table servidor add constraint ck_servidor_desligado_inativo check (desligado_em is null or not ativo);
