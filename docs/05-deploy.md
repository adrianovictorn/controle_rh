# Deploy em servidor com Docker

Três containers sobem juntos com `docker-compose.prod.yml`:

| Serviço | O que faz | Porta |
|---|---|---|
| `postgres` | Banco PostgreSQL 17, dados no volume `dados-postgres` | nenhuma publicada |
| `backend` | API Spring Boot (profile `prod`); aplica as migrations do Flyway ao iniciar | nenhuma publicada |
| `frontend` | nginx: serve o Angular e repassa `/api` ao backend | `127.0.0.1:8080` (só na própria máquina) |

O nginx que já existe no servidor recebe o HTTPS de `controlrh-calmeida.com.br` e repassa para `127.0.0.1:8080`.
Banco e API ficam só na rede interna do compose; nada do sistema é acessível sem passar pelo HTTPS.

```
navegador ──HTTPS──> nginx do servidor ──> 127.0.0.1:8080 (nginx do container) ──/api──> backend ──> postgres
```

## Requisitos do servidor

- Docker com o plugin Compose (`docker compose version`)
- 2 GB de RAM livres para o build das imagens; cerca de 1 GB para rodar
- DNS de `controlrh-calmeida.com.br` (e `www`) apontando para o IP do servidor
- nginx do servidor com certbot para o certificado HTTPS. **Não exponha o sistema em HTTP puro:** login, token e relatórios com dados pessoais trafegariam sem criptografia.
- Porta 8080 livre no servidor (`sudo ss -ltnp | grep 8080`). Se estiver ocupada, troque `PORTA_HTTP` no `.env` e no `proxy_pass` do nginx.

## Primeira instalação

```bash
git clone https://github.com/adrianovictorn/controle_rh.git
cd controle_rh
cp .env.example .env
```

Edite o `.env`:

| Variável | Como preencher |
|---|---|
| `POSTGRES_PASSWORD` | Senha forte: `openssl rand -base64 32` |
| `APP_JWT_SECRET` | Obrigatória: `openssl rand -base64 48`. Trocar depois desconecta todos os usuários. |
| `APP_ADMIN_LOGIN` / `APP_ADMIN_SENHA` | Primeiro administrador (senha de 10 a 72 caracteres). Só é criado com o banco vazio; a senha é trocada no primeiro acesso. Depois pode apagar as duas linhas. |
| `APP_ENTIDADE` | Nome (e CNPJ) do município no cabeçalho dos relatórios do TCM |
| `ENDERECO_HTTP` / `PORTA_HTTP` | Onde o container escuta: `127.0.0.1` e `8080`. Só mude a porta se a 8080 estiver em uso. |

Proteja o arquivo: `chmod 600 .env`. Ele nunca vai para o git.

Suba:

```bash
docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml logs -f backend   # aguarde "Started ControlerhApplication"
```

Confira localmente no servidor: `curl -I http://127.0.0.1:8080` deve responder `200`.

## nginx do servidor (HTTPS)

O arquivo pronto está em [deploy/nginx-servidor.conf](../deploy/nginx-servidor.conf). No servidor:

```bash
sudo cp deploy/nginx-servidor.conf /etc/nginx/sites-available/controlrh-calmeida.com.br
sudo ln -s /etc/nginx/sites-available/controlrh-calmeida.com.br /etc/nginx/sites-enabled/
sudo certbot --nginx -d controlrh-calmeida.com.br -d www.controlrh-calmeida.com.br
sudo nginx -t && sudo systemctl reload nginx
```

Se o nginx do servidor organiza os sites de outro jeito (ex.: tudo em `/etc/nginx/conf.d/`), copie só os blocos
`server` para lá. Se já existir um `server` para esse domínio, substitua o `location /` dele pelo do arquivo.

Se o certificado ainda não existe, o `nginx -t` reclama das linhas `ssl_certificate`. Nesse caso, comente os dois
blocos `listen 443` e ative só o bloco da porta 80, rode o certbot e depois descomente.

**Não remova** estas linhas do `location /`: sem elas o login responde 403 ("Invalid CORS request"), porque o
backend confere se a origem do navegador é o próprio domínio.

```nginx
proxy_set_header Host $host;
proxy_set_header X-Forwarded-Proto https;
proxy_set_header X-Forwarded-Port 443;
```

Acesse https://controlrh-calmeida.com.br, entre com o administrador inicial e troque a senha.

## Atualizar para uma nova versão

```bash
git pull
docker compose -f docker-compose.prod.yml up -d --build
```

As migrations novas rodam sozinhas ao iniciar o backend. **Faça um backup antes** (abaixo).

## Backup e restauração

O banco tem dados pessoais de servidores (LGPD): guarde os backups criptografados e com acesso restrito.

```bash
# Backup
docker compose -f docker-compose.prod.yml exec -T postgres \
  pg_dump -U controle -d controle_pagamento -Fc > backup-$(date +%F).dump

# Restauração (sobrescreve o banco atual)
docker compose -f docker-compose.prod.yml exec -T postgres \
  pg_restore -U controle -d controle_pagamento --clean --if-exists < backup-AAAA-MM-DD.dump
```

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| Backend não sobe: `APP_JWT_SECRET é obrigatória` | Variável vazia no `.env` |
| Backend não sobe: `APP_JWT_SECRET deve ter pelo menos 32 bytes` | Use `openssl rand -base64 48` |
| Login responde 403 "Invalid CORS request" | O nginx do servidor não repassa `Host`, `X-Forwarded-Proto https` e `X-Forwarded-Port 443` |
| 502 Bad Gateway no domínio | Containers parados ou porta diferente: `docker compose -f docker-compose.prod.yml ps` e `curl -I http://127.0.0.1:8080` |
| Upload recusado com 413 | Falta `client_max_body_size 11m;` no nginx do servidor |
| Esqueceu a senha do único ADMIN | Outro ADMIN redefine em Usuários. Se não houver, peça ajuda: não apague o volume do banco. |

## O que não vai para o servidor

Os arquivos reais de folha e retorno (`docs_ref/`, `dados-locais/`) ficam fora do git por LGPD. No servidor,
os arquivos são enviados pela tela de Importações, processados em memória e não ficam gravados em disco.
