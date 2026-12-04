package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TransacaoResponseDTO(
        String id,
        String itemAcervoId,
        /** Título do item licenciado (null se o item não existir mais). */
        String itemTitulo,
        String atletaId,
        BigDecimal valorTotal,
        BigDecimal valorRepasseAtleta,
        Instant dataTransacao,
        String status,
        String tipoLicenca,
        String linkPagamento
) {}