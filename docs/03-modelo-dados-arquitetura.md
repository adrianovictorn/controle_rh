# 03 — Modelo de dados e arquitetura

## 1. Conceitos

| Conceito | Origem | Papel |
|---|---|---|
| **Competência** | Resumo PDF ("Outubro / 2026") ou data do crédito do retorno | Agrupa folha, retorno e conciliação (`date`, sempre dia 1) |
| **Lançamento da folha** | Resumo por centro de custo (PDF) | O que **deveria** ser pago: servidor, centro de custo, líquido |
| **Ocorrência de retorno** | Arquivo de retorno (CNAB) | O que o banco **fez**: valor creditado e código de ocorrência |
| **Item de conciliação** | Calculado | Cruzamento lançamento × ocorrência → status |

A **matrícula** liga tudo. No retorno ela chega truncada em 6 dígitos, por isso `servidor.matricula_banco` é uma coluna gerada: `right('000000' || matricula, 6)`.

## 2. Diagrama ER

```mermaid
erDiagram
    USUARIO ||--o{ IMPORTACAO : "importa"
    USUARIO ||--o{ AUDITORIA : "gera"
    CENTRO_CUSTO ||--o{ SERVIDOR : "lota"
    CENTRO_CUSTO ||--o{ LANCAMENTO_FOLHA : "classifica"
    SERVIDOR ||--o{ LANCAMENTO_FOLHA : "recebe"
    SERVIDOR ||--o{ OCORRENCIA_RETORNO : "identificado em"
    IMPORTACAO ||--o{ LANCAMENTO_FOLHA : "origem (resumo)"
    IMPORTACAO ||--o{ OCORRENCIA_RETORNO : "origem (retorno)"
    CODIGO_OCORRENCIA ||--o{ OCORRENCIA_RETORNO : "classifica"
    SERVIDOR |o--o{ CONCILIACAO_ITEM : ""
    LANCAMENTO_FOLHA |o--o| CONCILIACAO_ITEM : "previsto"
    OCORRENCIA_RETORNO |o--o| CONCILIACAO_ITEM : "realizado"
    CENTRO_CUSTO |o--o{ CONCILIACAO_ITEM : ""

    USUARIO {
      bigint id PK
      varchar nome
      varchar login UK
      varchar senha_hash "BCrypt"
      varchar perfil "ADMIN | OPERADOR"
      boolean ativo
      timestamptz criado_em
      timestamptz ultimo_login_em
    }
    CENTRO_CUSTO {
      bigint id PK
      int codigo UK "ex.: 58"
      varchar descricao
      boolean ativo
    }
    SERVIDOR {
      bigint id PK
      varchar matricula UK "até 7 dígitos"
      char matricula_banco "gerada, 6 dígitos"
      varchar nome
      varchar cpf UK "PII, opcional"
      varchar cargo
      varchar cargo_exercido
      varchar regime
      bigint centro_custo_id FK
      boolean ativo
    }
    IMPORTACAO {
      bigint id PK
      varchar tipo "RETORNO_BANCARIO | RESUMO_FOLHA"
      varchar status "CONCLUIDA | REJEITADA"
      varchar nome_arquivo
      char hash_sha256 "único se CONCLUIDA"
      date competencia "nula só se REJEITADA"
      date data_credito
      char banco
      varchar codigo_empresa
      int total_registros
      numeric valor_total
      int qtd_pagos
      int qtd_rejeitados
      int qtd_pendentes
      int qtd_divergencias
      text mensagem_erro
      bigint usuario_id FK
      timestamptz importado_em
    }
    LANCAMENTO_FOLHA {
      bigint id PK
      bigint importacao_id FK
      date competencia
      int numero_folha
      varchar tipo_folha
      bigint servidor_id FK
      bigint centro_custo_id FK
      varchar regime
      numeric provento
      numeric desconto
      numeric liquido
    }
    OCORRENCIA_RETORNO {
      bigint id PK
      bigint importacao_id FK
      int sequencial
      char matricula_banco
      bigint servidor_id FK "nulo se sem cadastro"
      varchar nome_favorecido "PII"
      char agencia "PII"
      char razao_conta "PII"
      char conta "PII"
      char digito_conta "PII"
      numeric valor
      char codigo_lancamento
      char codigos_ocorrencia "8 posições"
      varchar resultado "PAGO | REJEITADO | PENDENTE"
    }
    CODIGO_OCORRENCIA {
      char banco PK
      char codigo PK
      varchar descricao
      varchar resultado "PAGO | REJEITADO | PENDENTE"
    }
    CONCILIACAO_ITEM {
      bigint id PK
      date competencia
      char matricula_banco
      bigint servidor_id FK
      bigint centro_custo_id FK
      bigint lancamento_folha_id FK
      bigint ocorrencia_retorno_id FK
      varchar status "PAGO | REJEITADO | PENDENTE | DIVERGENTE"
      varchar motivo "SEM_CADASTRO | SEM_RETORNO | FORA_DA_FOLHA | VALOR_DIVERGENTE | MATRICULA_AMBIGUA"
      boolean alerta_nome
      numeric valor_previsto
      numeric valor_retorno
    }
    AUDITORIA {
      bigint id PK
      bigint usuario_id FK
      varchar login
      varchar acao
      varchar entidade
      varchar entidade_id
      jsonb detalhe "sem PII"
      varchar ip
      timestamptz registrado_em
    }
```

## 3. Regras de conciliação

Executadas por competência após cada importação, seja de retorno ou de resumo. Os itens da competência são **recalculados por completo**, então o processo é idempotente.

1. **Conjunto esperado:** os lançamentos de folha da competência. Se nenhum resumo foi importado para ela, vale o conjunto de servidores ativos (sem valor previsto).
2. **Conjunto realizado:** as ocorrências de retorno da competência. Se houver mais de um retorno para a mesma matrícula (reprocessamento), vale a **mais recente**.
3. **Ligação:** feita por `matricula_banco`. Quando mais de um servidor tem a mesma `matricula_banco`, o desempate é pelo valor; se o empate persistir, o item é `DIVERGENTE / MATRICULA_AMBIGUA`.
4. **Status:**

| Situação | Status | Motivo |
|---|---|---|
| Esperado + retorno com ocorrência PAGO + valor igual | **PAGO** | |
| Esperado + retorno com ocorrência REJEITADO | **REJEITADO** | |
| Esperado + retorno com código PENDENTE ou desconhecido | **PENDENTE** | |
| Esperado e nenhum retorno da competência importado ainda | **PENDENTE** | |
| Retorno sem servidor cadastrado | **DIVERGENTE** | `SEM_CADASTRO` |
| Esperado sem ocorrência, havendo retorno importado na competência | **DIVERGENTE** | `SEM_RETORNO` |
| Servidor cadastrado recebeu crédito, mas não está na folha da competência | **DIVERGENTE** | `FORA_DA_FOLHA` |
| Pago, mas valor ≠ líquido previsto | **DIVERGENTE** | `VALOR_DIVERGENTE` |
| Matrícula truncada coincide com 2+ servidores | **DIVERGENTE** | `MATRICULA_AMBIGUA` |

5. **Alerta de nome** (`alerta_nome`): o nome do favorecido no retorno não contém o primeiro e o último nome do servidor. É só um sinal visual e não altera o status.

## 4. Arquitetura

```mermaid
flowchart TB
  subgraph Browser
    UI[Angular + Carbon]
  end
  subgraph Backend[Spring Boot - monólito modular]
    SEC[auth: JWT filter + Spring Security]
    API[Controllers REST /api]
    IMP[importacao]
    CNAB[cnab: parser CNAB 200 - puro]
    PDF[folha: parser resumo PDF - PDFBox]
    CON[conciliacao: motor puro + serviço]
    REL[relatorio: POI / OpenPDF]
    AUD[auditoria]
    CAD[centrocusto / servidor / usuario]
  end
  DB[(PostgreSQL + Flyway)]
  UI -->|HTTPS + Bearer| SEC --> API
  API --> IMP --> CNAB
  IMP --> PDF
  IMP --> CON
  API --> CON
  API --> REL
  API --> CAD
  IMP --> AUD
  REL --> AUD
  IMP & CON & REL & CAD & AUD --> DB
```

**Decisões**
- **Monólito modular**, com pacotes por funcionalidade. O volume é pequeno (centenas de registros por mês) e não justifica microsserviços.
- **Parsers e motor de conciliação são classes puras**, sem Spring nem JPA. Isso permite testá-los com os arquivos reais sem subir banco.
- **Importação transacional:** o arquivo é lido inteiro e validado (tamanho das linhas, sequenciais, soma do trailer) antes de gravar qualquer dado. Uma falha é registrada como `REJEITADA` em transação separada.
- **O arquivo bruto não é guardado.** Ficam só o hash SHA-256, que bloqueia a reimportação, e os campos extraídos.
- **Stack:** Java 21, Spring Boot 4.2, PostgreSQL, Flyway, JJWT, PDFBox 3, Apache POI, OpenPDF; Angular 20+ com `carbon-components-angular`.

## 5. API REST (resumo)

| Método | Rota | Perfil | Status |
|---|---|---|---|
| POST | `/api/auth/login` `{login, senha}` → `{token, tipo, expiraEm, usuario}` | público | ✅ |
| GET | `/api/auth/eu` | ADMIN, OPERADOR | ✅ |
| PUT | `/api/auth/senha` `{senhaAtual, novaSenha}` | ADMIN, OPERADOR | ✅ |
| GET | `/api/centros-custo`, `/api/centros-custo/{id}` | ADMIN, OPERADOR | ✅ |
| POST, PUT | `/api/centros-custo`, `/api/centros-custo/{id}` | ADMIN | ✅ |
| GET | `/api/servidores?centroCustoId=&ativo=&busca=&page=&size=&sort=`, `/api/servidores/{id}` | ADMIN, OPERADOR | ✅ |
| POST, PUT | `/api/servidores`, `/api/servidores/{id}` | ADMIN | ✅ |
| POST | `/api/importacoes/resumo` (multipart `arquivo`, PDF) | ADMIN, OPERADOR | ✅ |
| POST | `/api/importacoes/retorno` (multipart `arquivo`; `competencia=2026-10` opcional) | ADMIN, OPERADOR | ✅ |
| GET | `/api/importacoes?page=&size=` (histórico) | ADMIN, OPERADOR | ✅ |
| GET | `/api/conciliacao?competencia=2026-10&centroCustoId=&status=` | ADMIN, OPERADOR | ✅ |
| GET | `/api/conciliacao/competencias` | ADMIN, OPERADOR | ✅ |
| POST | `/api/conciliacao/{competencia}/recalcular` | ADMIN | ✅ |
| GET | `/api/codigos-ocorrencia/{banco}` | ADMIN, OPERADOR | ✅ |
| PUT | `/api/codigos-ocorrencia/{banco}/{codigo}` (reclassifica créditos já importados) | ADMIN | ✅ |
| GET | `/api/relatorios/totais?competencia=2026-10` (JSON) | ADMIN, OPERADOR | ✅ |
| GET | `/api/relatorios/totais/xlsx?competencia=`, `/api/relatorios/totais/pdf?competencia=` (download, `Cache-Control: no-store`, auditado) | ADMIN, OPERADOR | ✅ |
| GET | `/api/relatorios/centros?competencia=&centro=` (totais de um centro em PDF; sem `centro`, ZIP com um PDF de cada) | ADMIN, OPERADOR | ✅ |
| GET | `/api/relatorios/nominal?competencia=&centro=` (relação nominal: matrícula, nome e valores, sem CPF nem conta; PDF ou ZIP; auditado como `RELATORIO_NOMINAL_EXPORTADO`) | ADMIN | ✅ |
| GET, POST, PUT | `/api/usuarios`, `/api/usuarios/{id}` | ADMIN | ✅ |

**Autenticação:** JWT HS256 no header `Authorization: Bearer`, validade padrão de 2 h (`app.jwt.expiracao`). O perfil é lido do banco a cada requisição: desativar ou rebaixar um usuário vale na hora. Após 5 falhas de login em 15 min o login fica bloqueado (429). Senhas com BCrypt, de 10 a 72 caracteres. O primeiro ADMIN vem de `APP_ADMIN_LOGIN`/`APP_ADMIN_SENHA` quando a tabela de usuários está vazia; o sistema impede ficar sem nenhum ADMIN ativo.

Erros seguem a RFC 9457 (`application/problem+json`): 400 validação, 401 não autenticado, 403 sem permissão, 404 não encontrado, 409 arquivo já importado (com `importacaoId`), 413 arquivo acima de 10 MB, 422 arquivo recusado ou regra de negócio, 429 login bloqueado.

Conta e CPF saem sempre mascarados nas respostas (`****4306`, `***.***.123-**`). O nome do favorecido (titular da conta no banco) só é enviado quando há alerta de nome ou a matrícula não tem cadastro.
