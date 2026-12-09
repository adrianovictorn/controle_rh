import { ItemConciliacao } from '../core/modelos';
import { bytesUtf8, filtrarItens, problemaNovaSenha } from '../core/regras';

function item(matricula: string, nome: string | null): ItemConciliacao {
  return {
    id: 1, matricula, matriculaBanco: matricula.padStart(6, '0').slice(-6), servidorId: 1, nome, centroCusto: null,
    status: 'PAGO', motivo: null, alertaNome: false, nomeFavorecido: null, valorPrevisto: 10, valorRetorno: 10,
    agencia: null, conta: '****1234', codigosOcorrencia: ['00'],
  };
}

describe('filtro da conciliação', () => {
  const itens = [item('9311', 'JOSÉ DA SILVA'), item('1888001', 'MARIA SOUZA'), item('999999', null)];

  it('busca por nome sem acento e sem diferenciar maiúsculas', () => {
    expect(filtrarItens(itens, 'jose').map((i) => i.matricula)).toEqual(['9311']);
  });

  it('busca pela matrícula ou pela matrícula truncada do banco', () => {
    expect(filtrarItens(itens, '1888001').length).toBe(1);
    expect(filtrarItens(itens, '888001').length).toBe(1);
  });

  it('busca vazia devolve tudo, inclusive créditos sem cadastro', () => {
    expect(filtrarItens(itens, '  ').length).toBe(3);
  });
});

describe('regras da nova senha', () => {
  it('conta bytes UTF-8 (acento ocupa 2)', () => {
    expect(bytesUtf8('abc')).toBe(3);
    expect(bytesUtf8('ç')).toBe(2);
  });

  it('valida tamanho, limite do BCrypt, repetição e confirmação', () => {
    expect(problemaNovaSenha('curta', 'curta', 'x')).toContain('10 caracteres');
    expect(problemaNovaSenha('ç'.repeat(40), 'ç'.repeat(40), 'x')).toContain('72 bytes');
    expect(problemaNovaSenha('mesma-senha-1', 'mesma-senha-1', 'mesma-senha-1')).toContain('diferente');
    expect(problemaNovaSenha('senha-nova-ok', 'outra-coisa', 'x')).toContain('confirmação');
    expect(problemaNovaSenha('senha-nova-ok', 'senha-nova-ok', 'x')).toBeNull();
  });
});
