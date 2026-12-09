import { competencia, data, moeda } from './formato';

describe('formato', () => {
  it('formata moeda em pt-BR', () => {
    // Intl usa espaço não separável entre "R$" e o número.
    expect(moeda(1133.23).replace(/\s/g, ' ')).toBe('R$ 1.133,23');
    expect(moeda(661757.75).replace(/\s/g, ' ')).toBe('R$ 661.757,75');
    expect(moeda(null)).toBe('—');
  });

  it('formata competência e data sem conversão de fuso', () => {
    expect(competencia('2026-10')).toBe('10/2026');
    expect(competencia(null)).toBe('—');
    expect(data('2026-10-29')).toBe('29/10/2026');
  });
});
