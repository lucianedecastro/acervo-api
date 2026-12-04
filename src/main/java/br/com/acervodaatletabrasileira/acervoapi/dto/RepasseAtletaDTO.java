package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.math.BigDecimal;

/**
 * Divisão própria de uma atleta (exceção à regra global).
 *
 * @param percentualRepasseAtleta fração de 0 a 1 (ex.: 0.90 = 90%),
 *                                mesmo formato da ConfiguracaoFiscal.
 */
public record RepasseAtletaDTO(
        String atletaId,
        String nome,
        BigDecimal percentualRepasseAtleta
) {}
