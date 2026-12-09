# Frontend — Controle de Pagamento

Angular 21 (standalone, signals) com IBM Carbon (`carbon-components-angular` 6, tema white, fontes IBM Plex servidas localmente).

## Rodar em desenvolvimento

Pré-requisitos: Node 22.12+ e o backend rodando em `http://localhost:8080` (ver `backend/`).

```bash
npm install          # se o npm 10.9 falhar com "edgesOut", use: npx npm@11 install
npm start            # http://localhost:4200 — /api é encaminhado ao backend (proxy.conf.json)
```

Para não enviar telemetria da IBM na instalação dos pacotes Carbon: `IBM_TELEMETRY_DISABLED=true`.

## Testes e build

```bash
npx ng test --watch=false   # Vitest
npx ng build                # saída em dist/frontend/browser
```

## Telas

| Rota | Perfil | Conteúdo |
|---|---|---|
| `/login` | público | Login (troca de senha obrigatória no primeiro acesso) |
| `/conciliacao` | todos | Status de pagamento por servidor; filtros por competência, centro de custo, status e busca |
| `/importacoes` | todos | Upload do resumo (PDF) e do retorno (CNAB) + histórico |
| `/relatorios` | todos | Totais por centro de custo; download Excel/PDF |
| `/servidores`, `/centros-custo` | todos (edição: ADMIN) | Cadastros |
| `/codigos-ocorrencia`, `/usuarios` | ADMIN | Tabela de ocorrências do banco e usuários |

## Segurança

- O token JWT fica em memória e em `sessionStorage` (some ao fechar a aba); nunca em `localStorage` nem na URL.
- O interceptor só envia o token para `/api` e nunca na chamada de login; 401 encerra a sessão.
- CPF e conta chegam mascarados da API; o formulário de servidor não reexibe o CPF.
- As permissões de tela são só conveniência: quem garante o acesso é o backend.
