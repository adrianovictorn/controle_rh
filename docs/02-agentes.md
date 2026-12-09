# 02 — Agentes do projeto

As definições completas ficam em `.claude/agents/`. Para chamar um agente, peça ao Claude Code pelo nome (ex.: "use o agente qa-testes para validar o parser").

| Agente | Responsabilidade | Entradas | Saídas | Pronto quando |
|---|---|---|---|---|
| `analista-layouts-bancarios` | Identificar remessa × retorno, mapear posições CNAB e códigos de ocorrência | `docs_ref/`, manuais do banco | `docs/01`, seed de `codigo_ocorrencia` | Posições 1–200 mapeadas e totais do trailer conferidos |
| `modelador-dados` | Modelo relacional, migrations Flyway, entidades JPA | `docs/01`, requisitos | `db/migration/V*.sql`, entidades, ER em `docs/03` | Sobe com `ddl-auto=validate` e as migrations rodam do zero |
| `backend-api` | Parsers, importação, conciliação, REST, JWT, relatórios | Modelo de dados, layouts | Código em `backend/src/main` | `mvn test` verde, rotas protegidas, totais reais batem |
| `frontend-carbon` | Telas Angular + Carbon | Contrato da API | Código em `frontend/` | `ng build` / `ng test` verdes e telas funcionando contra a API |
| `qa-testes` | Testes de parser, conciliação e totais | Código, `docs_ref/` | Testes em `backend/src/test` | Casos obrigatórios cobertos e 217 / R$ 661.757,75 conferidos |
| `revisor-seguranca-lgpd` | Mascaramento, logs, permissões, auditoria | Todo o código | Relatório de achados (não edita código) | Nenhum achado de severidade alta aberto |

## Fluxo entre agentes

```mermaid
flowchart LR
  A[analista-layouts-bancarios] -->|layout + códigos| M[modelador-dados]
  A -->|layout| B[backend-api]
  M -->|schema + entidades| B
  B -->|contrato REST| F[frontend-carbon]
  B --> Q[qa-testes]
  F --> Q
  Q -->|bugs| B
  B --> S[revisor-seguranca-lgpd]
  F --> S
  S -->|achados| B
  S -->|achados| F
```

O revisor de segurança é um **portão** ao fim de cada etapa: a etapa só fecha sem achados de severidade alta.
