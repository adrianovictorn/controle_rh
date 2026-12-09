# multibanco

Leitura de retornos e conciliação com vários bancos. Módulo **independente**: Java puro, sem Spring, sem banco de dados e sem ligação com `backend/` ou `frontend/`. Apagar esta pasta não afeta o sistema.

```
mvn test
```

| Pacote | Papel |
|---|---|
| `modelo` | Retorno padronizado, igual para todos os bancos; `Convenio` e `Identificador` (matrícula, matrícula truncada, CPF) |
| `leitura` | `SeletorLeitor` escolhe o leitor pelo conteúdo; `LeitorBradesco200`; `LeitorCnab240` + `PerfilCnab240` |
| `conciliacao` | `MotorMultibanco`: concilia por convênio |

## Situação dos layouts

| Layout | Validado com arquivo real | Em `SeletorLeitor.padrao()` |
|---|---|---|
| Bradesco CNAB 200 | Sim (217 créditos, R$ 661.757,75) | Sim |
| CNAB 240 FEBRABAN | **Não**, só com arquivos fictícios | Não |

Para adicionar um banco: obter um retorno real (ou o manual), criar o `PerfilCnab240` ou um `LeitorRetorno`, testar e só então incluir em `padrao()`. Ponto mais incerto: o que o "seu número" (segmento A, pos. 74–93) contém.

## Regras de conciliação
- `SEM_RETORNO` só quando o convênio **daquele servidor** já retornou; antes, `PENDENTE`. Convênio desconhecido: só depois que todos os ativos retornarem.
- Reprocessamento substitui créditos do mesmo convênio e servidor, nunca os de outro banco.
- Matrícula e CPF que se contradizem geram `IDENTIFICADORES_CONFLITANTES`.
- Matrícula truncada ou CPF com mais de um vínculo: desempata por convênio e depois por valor; senão, `MATRICULA_AMBIGUA`.
- Mais de um crédito não rejeitado gera `PAGAMENTO_MULTIPLO`. Se os pagamentos divididos forem legítimos, a regra precisa mudar.
- Código de ocorrência desconhecido nunca vira `PAGO`.

## Diferença em relação ao motor atual
Com um só convênio os resultados são iguais, exceto quando **o mesmo arquivo** traz a matrícula repetida: o motor atual fica com o último crédito e descarta o outro; este mantém os dois.

## Roteiro de migração
1. Versionar o projeto e fazer backup do banco antes de começar.
2. Copiar os pacotes para o backend e trocar o parser em `ImportacaoRetornoService` pelo `SeletorLeitor`.
3. Migration nova (nunca editar as existentes): tabela de convênios; convênio do servidor, com vigência; `importacao.convenio_id`; `ocorrencia_retorno` com conta de 12 posições, 5 códigos de ocorrência, CPF e matrícula maior que 6 dígitos; novos motivos na constraint `ck_conciliacao_motivo`. Associar os dados atuais ao convênio Bradesco.
4. Rodar os dois motores sobre os dados reais e comparar antes de trocar `MotorConciliacao`.
5. Adaptar: `conciliacao_item` guarda um crédito por item, e aqui são vários; `DefinicaoCompetencia` compara por matrícula de 6 dígitos; `servidor.cpf` é único, o que impede dois vínculos da mesma pessoa.
6. Telas: convênios, códigos por banco (hoje fixa em `237`), filtros e relatórios.
7. LGPD: revisar o armazenamento de CPF e conta antes de produção.
