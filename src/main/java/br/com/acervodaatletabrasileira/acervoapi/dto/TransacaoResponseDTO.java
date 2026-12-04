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
        String linkPagamento,
        /** Comissão da plataforma calculada na venda (bruto - repasse). */
        BigDecimal valorComissaoPlataforma,
        /** Tarifa do Asaas, conhecida depois do pagamento. */
        BigDecimal taxaGateway,
        /** Sobra da plataforma: comissão - tarifa. */
        BigDecimal valorLiquidoPlataforma,
        /** Status bruto no Asaas (PENDING, RECEIVED...). */
        String statusGateway,
        /** Motivo quando a cobrança não pôde ser criada. */
        String erroGateway
) {}