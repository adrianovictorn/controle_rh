# 04 — Plano de implementação

Cada etapa termina com `mvn test` (e, a partir da etapa 5, `ng build`) verde e com a revisão do agente `revisor-seguranca-lgpd`.

| # | Etapa | Agentes | Entregas | Pronto quando | Status |
|---|---|---|---|---|---|
| 1 | **Parser do retorno + motor de conciliação** | backend-api, qa-testes | Pacote `cnab` (CNAB 200 Bradesco), pacote `conciliacao` (motor puro), testes com arquivos sintéticos e reais | Arquivo real: 217 registros, R$ 661.757,75; todos os casos de divergência cobertos | ✅ concluída |
| 2 | **Schema e persistência** | modelador-dados | Migration `V1__schema_inicial.sql`, entidades JPA, repositórios, seed de `codigo_ocorrencia` | Sobe com `ddl-auto=validate` sobre PostgreSQL | ✅ concluída |
| 3 | **Importação do resumo (PDF)** | backend-api, qa-testes | Parser PDFBox por coordenadas; cria/atualiza centros de custo, servidores e lançamentos da folha | PDFs reais: 16 centros de custo, 217 servidores, totais de cada centro de custo conferidos | ✅ concluída (inclui o `ConciliacaoService`, antecipado da etapa 4) |
| 4 | **Serviços e API** | backend-api | Importação de retorno (hash, histórico, auditoria), conciliação persistida, CRUD de centro de custo e servidor, endpoints de consulta | Fluxo completo via API: importar resumo → importar retorno → consultar conciliação | ✅ concluída |
| 5 | **Autenticação** | backend-api, revisor-seguranca-lgpd | JWT, BCrypt, perfis ADMIN/OPERADOR, usuário ADMIN inicial via variável de ambiente, auditoria de login | Matriz de permissões de `docs/03` coberta por testes | ✅ concluída (revisão LGPD: achado ALTO corrigido) |
| 6 | **Relatórios** | backend-api | Totais pagos/rejeitados por centro de custo em Excel e PDF | Totais do relatório = totais da conciliação | ✅ concluída |
| 7 | **Frontend Carbon** | frontend-carbon | Projeto Angular, UI Shell, login, cadastros, importação, conciliação, histórico, relatórios | Todas as telas funcionando contra a API | ✅ concluída (Angular 21; o 22 exige Node 22.22.3+) |
| 8 | **Endurecimento** | qa-testes, revisor-seguranca-lgpd | Testes de integração (Testcontainers), revisão LGPD final, `README` de operação | Nenhum achado de severidade alta; docker compose sobe tudo | |

## Pendências externas
- **Manual do Bradesco** com a tabela de códigos de ocorrência do retorno de crédito em conta. Enquanto ele não chega, só `00` = PAGO está cadastrado, e os demais códigos entram como PENDENTE até um ADMIN classificá-los.
- **Docker** precisa estar em execução para o PostgreSQL local (`compose.yaml`) e para os testes de integração (Testcontainers, `postgres:17-alpine`).

## Achados da revisão de segurança (etapa 5) deixados para depois
- **Limite de tentativas por IP** e contagem atômica do bloqueio de login (hoje o bloqueio é por conta). Etapa 8, idealmente no proxy reverso.
- **Bloqueio por conta pode ser usado para travar o ADMIN** (5 tentativas a cada 15 min). Avaliar atraso progressivo em vez de bloqueio total. Etapa 8.
- **Dependências em SNAPSHOT** (Spring Boot 4.2.0-SNAPSHOT): mantido por decisão do usuário. Antes de produção, fixar a versão GA e incluir verificação de CVEs no CI.
- ~~Troca de senha obrigatória no primeiro acesso~~: feita na etapa 7 (ADMIN inicial, usuário criado ou senha redefinida pelo ADMIN; imposta pelo servidor).
- **IP real atrás de proxy** (`server.forward-headers-strategy` + proxies confiáveis): configuração de implantação, etapa 8.
- **Retenção** da tabela `auditoria` e das contas em `ocorrencia_retorno`; avaliar criptografia de coluna para conta e CPF.

## Notas da etapa 7
- **Angular 21** em vez de 22: o CLI 22 exige Node 22.22.3+ e a máquina tem 22.19. Atualizar o Node e rodar `ng update @angular/core@22 @angular/cli@22`.
- **Teste de ponta a ponta** (navegador real, dados fictícios) encontrou um defeito: o frontend enviava o token antigo no login logo após a troca de senha e o filtro JWT o recusava. Corrigido nos dois lados (o login ignora `Authorization`; o frontend não o envia) e o token passou a carregar a emissão em milissegundos, fechando a janela em que um token do mesmo segundo da troca continuava válido.
