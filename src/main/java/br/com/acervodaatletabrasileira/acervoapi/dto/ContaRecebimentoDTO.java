package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;

/**
 * O que falta para uma atleta poder receber por licenciamento (visão do admin).
 * Cobrar exige: identidade verificada, contrato validado e conta Asaas (walletId).
 */
public record ContaRecebimentoDTO(
        String atletaId,
        String nome,
        String walletId,
        boolean identidadeVerificada,
        boolean contratoValidado,
        int itensParaLicenciamento,
        boolean prontaParaReceber
) {
    public static ContaRecebimentoDTO fromModel(Atleta a, int itensParaLicenciamento) {
        boolean identidade = a.getStatusVerificacao() == Atleta.StatusVerificacao.VERIFICADO;
        boolean contrato = a.contratoValidado();
        String wallet = a.getGatewayAccountId();
        boolean temWallet = wallet != null && !wallet.isBlank();
        return new ContaRecebimentoDTO(a.getId(), a.getNome(), wallet, identidade, contrato,
                itensParaLicenciamento, identidade && contrato && temWallet);
    }
}
