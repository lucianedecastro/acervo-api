package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.math.BigDecimal;
import java.util.Map;

public record AdminDashboardStatsDTO(
        long totalAtletas,
        long totalItensAcervo,
        long totalModalidades,
        long itensAguardandoPublicacao,
        Map<String, Long> itensPorTipo,

        // Novos campos financeiros para a gestão
        BigDecimal faturamentoTotalBruto,
        BigDecimal totalComissoesPlataforma,
        /** Tarifas cobradas pelo Asaas nas vendas pagas (saem da parte da plataforma). */
        BigDecimal totalTaxasGateway,
        /** O que fica de fato com a plataforma: comissões menos tarifas. */
        BigDecimal totalLiquidoPlataforma
) {}