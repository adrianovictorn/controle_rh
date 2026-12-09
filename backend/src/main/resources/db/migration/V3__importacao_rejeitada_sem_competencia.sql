-- Uma importação rejeitada pode não ter competência (ex.: o arquivo nem pôde ser lido).
alter table importacao alter column competencia drop not null;
alter table importacao add constraint ck_importacao_competencia_obrigatoria
    check (status = 'REJEITADA' or competencia is not null);
