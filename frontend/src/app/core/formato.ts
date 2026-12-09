import { Pipe, PipeTransform } from '@angular/core';
import { MotivoDivergencia, StatusConciliacao } from './modelos';

const MOEDA = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const DATA_HORA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' });

/** 1133.23 → "R$ 1.133,23"; nulo → "—". */
export function moeda(valor: number | null | undefined): string {
  return valor === null || valor === undefined ? '—' : MOEDA.format(valor);
}

/** "2026-10" → "10/2026". */
export function competencia(valor: string | null | undefined): string {
  if (!valor) {
    return '—';
  }
  const [ano, mes] = valor.split('-');
  return `${mes}/${ano}`;
}

/** "2026-10-29" → "29/10/2026" (sem conversão de fuso: é uma data, não um instante). */
export function data(valor: string | null | undefined): string {
  if (!valor) {
    return '—';
  }
  const [ano, mes, dia] = valor.split('-');
  return `${dia}/${mes}/${ano}`;
}

export function dataHora(valor: string | null | undefined): string {
  return valor ? DATA_HORA.format(new Date(valor)) : '—';
}

export const ROTULO_STATUS: Record<StatusConciliacao, string> = {
  PAGO: 'Pago',
  REJEITADO: 'Rejeitado',
  PENDENTE: 'Pendente',
  DIVERGENTE: 'Divergente',
};

/** Cores de Tag do Carbon definidas para o projeto (docs/02, agente frontend-carbon). */
export const COR_STATUS: Record<StatusConciliacao, string> = {
  PAGO: 'green',
  REJEITADO: 'red',
  PENDENTE: 'warm-gray',
  DIVERGENTE: 'magenta',
};

export const ROTULO_MOTIVO: Record<MotivoDivergencia, string> = {
  SEM_CADASTRO: 'Crédito sem servidor cadastrado',
  SEM_RETORNO: 'Sem crédito no retorno',
  FORA_DA_FOLHA: 'Recebeu sem estar na folha',
  VALOR_DIVERGENTE: 'Valor diferente do líquido',
  MATRICULA_AMBIGUA: 'Matrícula ambígua',
};

@Pipe({ name: 'moeda' })
export class MoedaPipe implements PipeTransform {
  transform(valor: number | null | undefined): string {
    return moeda(valor);
  }
}

@Pipe({ name: 'competencia' })
export class CompetenciaPipe implements PipeTransform {
  transform(valor: string | null | undefined): string {
    return competencia(valor);
  }
}

@Pipe({ name: 'data' })
export class DataPipe implements PipeTransform {
  transform(valor: string | null | undefined): string {
    return data(valor);
  }
}

@Pipe({ name: 'dataHora' })
export class DataHoraPipe implements PipeTransform {
  transform(valor: string | null | undefined): string {
    return dataHora(valor);
  }
}
