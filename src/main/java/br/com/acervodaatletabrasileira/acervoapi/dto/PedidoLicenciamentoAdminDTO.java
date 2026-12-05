package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Linha da tela "Pedidos de licenciamento" (curadoria). */
public record PedidoLicenciamentoAdminDTO(
        String id,
        String status,
        String origem,
        String itemAcervoId,
        String itemTitulo,
        String atletaId,
        String atletaNome,
        String nomeLicenciado,
        String documentoLicenciado,
        String emailLicenciado,
        String telefoneLicenciado,
        String tipoUso,
        String descricaoUso,
        BigDecimal valor,
        Integer prazoMeses,
        String motivoNegativa,
        String transacaoId,
        String statusFinanceiro,
        String linkPagamento,
        String erroGateway,
        Instant pagamentoConfirmadoEm,
        Instant linkDownloadEnviadoEm,
        Instant downloadExpiraEm,
        Integer downloadsRealizados,
        String blockchainTxId,
        Instant criadoEm
) {}
