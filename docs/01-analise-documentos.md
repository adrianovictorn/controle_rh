# 01 — Análise dos documentos de origem

> Status: **validada** em 16/11/2026. Os arquivos reais ficam em `docs_ref/`, fora do controle de versão por conterem dados pessoais.

## 1. Inventário

| Arquivo | Natureza | Formato |
|---|---|---|
| `BRADEFETIVO.txt` | **Remessa** (prefeitura → Bradesco) | CNAB 200, 219 linhas |
| `FP291001 EFETIVO..txt` | **Retorno** (Bradesco → prefeitura) | CNAB 200, 219 linhas |
| `RESUMO CENTRO DE CUSTO EFETIVO.pdf` | Folha 10/2026, regime 2 – Cargo Efetivo (126 servidores) | PDF (relatório do sistema de folha) |
| `RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf` | Folha 10/2026, regime 14 – Efetivo Professores (91 servidores) | PDF |

O sistema de folha só exporta **PDF** (não gera CSV/XLS). Não existe arquivo separado de "relação de efetivos": os PDFs são a fonte do cadastro (matrícula, nome, cargo, regime, centro de custo, provento, desconto, líquido).

## 2. Remessa × retorno

O arquivo de **retorno** é o documento central do sistema. Evidências de que `FP291001` é o retorno:

1. Header, pos. 3–9: `REMESSA` × `RETORNO`.
2. Pos. 143–150 do detalhe: em branco na remessa, `00000000` (ocorrências) no retorno.
3. Razão da conta (pos. 68–72): `00000` enviada → `07050`/`07380` preenchida pelo banco.
4. Nome da empresa: o banco devolve o nome cadastrado (`MUNICIPIO DE CONCEICAO DO`).
5. Nome do favorecido: o banco devolve o nome do titular cadastrado (31 diferenças).

Total dos dois arquivos: **217 créditos, R$ 661.757,75** (confere com o trailer).

## 3. Layout CNAB 200 Bradesco — crédito em conta (serviço 03)

Posições 1-based, inclusivas. Linhas de exatamente 200 caracteres, terminadas em CRLF.

### Header (tipo `0`)
| Pos. | Tam. | Campo | Exemplo |
|---|---|---|---|
| 001 | 1 | Tipo de registro | `0` |
| 002 | 1 | Código da operação | `1` |
| 003–009 | 7 | Literal | `RETORNO` |
| 010–011 | 2 | Código do serviço | `03` |
| 012–026 | 15 | Literal do serviço | `CREDITO C/C` |
| 027–031 | 5 | Agência da empresa | `03513` |
| 032–036 | 5 | Razão da conta | `07050` |
| 037–043 | 7 | Conta da empresa | `0002149` |
| 044 | 1 | Dígito | `0` |
| 047–051 | 5 | Código da empresa no banco | `45567` |
| 052–076 | 25 | Nome da empresa | |
| 077–079 | 3 | Código do banco | `237` |
| 080–094 | 15 | Nome do banco | `BRADESCO` |
| 095–102 | 8 | Data de gravação (DDMMAAAA) | `29102026` |
| 103–110 | 8 | Densidade | `01600BPI` |
| 111–118 | 8 | Data do crédito (DDMMAAAA) | `29102026` |
| 120 | 1 | Moeda | `N` |
| 195–200 | 6 | Sequencial | `000001` |

### Detalhe (tipo `1`)
| Pos. | Tam. | Campo | Observação |
|---|---|---|---|
| 001 | 1 | Tipo de registro | `1` |
| 063–067 | 5 | Agência do favorecido | |
| 068–072 | 5 | Razão da conta | só no retorno |
| 073–079 | 7 | Conta | |
| 080 | 1 | Dígito da conta | |
| 083–120 | 38 | Nome do favorecido | **não usar como chave** |
| 121–126 | 6 | **Matrícula** | chave do servidor (ver §4) |
| 127–139 | 13 | Valor do crédito (2 decimais) | = Líquido do resumo |
| 140–142 | 3 | Código do lançamento | `298` (salário) |
| 143–150 | 8 | **Ocorrências** (até 4 × 2 dígitos) | `00` = sem rejeição |
| 195–200 | 6 | Sequencial | |

### Trailer (tipo `9`)
| Pos. | Tam. | Campo |
|---|---|---|
| 002–014 | 13 | Valor total (2 decimais) |
| 195–200 | 6 | Sequencial |

### Códigos de ocorrência
Nos arquivos analisados todas as ocorrências são `00`. A tabela de rejeições do Bradesco **não está confirmada** — por isso o sistema mantém uma tabela configurável `codigo_ocorrencia` (código → resultado). Código desconhecido = **Pendente** até ser classificado por um ADMIN.

## 4. Matrícula

| Documento | Formato | Exemplo |
|---|---|---|
| Retorno/remessa | 6 dígitos, zeros à esquerda | `009311` (exemplo fictício) |
| Resumo (PDF) | 3 a 7 dígitos, sem zeros | `9311` (exemplo fictício) |

**Truncamento:** 5 servidores têm matrícula de 7 dígitos (todas começando por `175`); o banco grava apenas os 6 últimos (ex. fictício: `1888001` → `888001`). Regra de ligação:

```
matricula_banco = últimos 6 dígitos de ('000000' + matricula)
-- em SQL: right('000000' || matricula, 6)   (não use lpad: ele trunca strings maiores)
```

Se mais de um servidor tiver a mesma `matricula_banco`, desempata pelo valor líquido; persistindo empate → divergência `MATRICULA_AMBIGUA`.

## 5. Resultado do cruzamento (10/2026)

- 217 × 217 matrículas, 100% de correspondência nos dois sentidos.
- 16 centros de custo; o centro de custo só existe no PDF.
- Valor do crédito = Líquido do PDF.
- 31 nomes diferentes entre remessa e retorno (abreviações e titular da conta). Um caso de nome totalmente distinto (conta em nome de terceiro) → **alerta**, não divergência.
- CPF não consta em nenhum documento → campo opcional no cadastro.

## 6. Leitura do PDF

A extração de texto simples (`pdftotext -layout`) desalinha colunas em ~5% das linhas. O `ResumoFolhaPdfParser` lê com **PDFBox por coordenadas**:

- Páginas em paisagem, layout idêntico nas 24 páginas. Rótulos da tabela em X fixo: Matrícula 18, Nome 67, Cargo 232, Cargo Exercido 371, Regime 516; colunas numéricas alinhadas à direita em 649, 698, 743, 783 e 824.
- Caracteres com Y a até 2pt de distância formam uma linha. Cada caractere vai para a coluna pelo centro do seu X; as faixas vêm do cabeçalho da tabela de cada página.
- **Texto longo quebra dentro da célula**: a primeira parte sobe ~1pt e o restante aparece numa linha visual ~7pt abaixo, sem matrícula nem valores. Essa linha de continuação é anexada ao servidor anterior (caso real: um nome com mais de 38 caracteres).
- Um centro de custo pode continuar na página seguinte; os totais aparecem só no fim dele.

Validações que recusam o arquivo:
- `Total de Funcionários`, `Total Provento`, `Total Desconto` e `Total Líquido` de cada centro de custo = soma das linhas lidas;
- líquido de cada linha = provento − desconto;
- matrícula repetida no arquivo; competência diferente entre páginas; centro de custo sem totais.

Conferência com os arquivos reais: 217 linhas, 16 centros de custo, todos os líquidos iguais ao retorno e todos os nomes iguais aos da remessa (38 primeiros caracteres).
