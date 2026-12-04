package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;

import java.time.Instant;

/**
 * Situação do contrato de cessão de uma atleta (curadoria e a própria atleta).
 * Não traz o link do arquivo: ele é privado e sai só por /contrato/arquivo.
 */
public record ContratoAtletaDTO(
        String atletaId,
        String nome,
        Atleta.CategoriaAtleta categoria,
        Atleta.StatusContrato status,
        boolean temArquivo,
        Instant enviadoEm,
        String enviadoPor,
        String hashArquivo,
        Atleta.ConferenciaAssinatura conferencia,
        Atleta.TipoAssinaturaContrato tipoAssinatura,
        Atleta.SignatarioContrato signatario,
        String nomeSignatario,
        String vinculoSignatario,
        String validadoPor,
        Instant validadoEm,
        String motivoRecusa,
        StatusBlockchain statusBlockchain,
        String blockchainTxId,
        String blockchainExplorerUrl,
        Instant blockchainRegistradoEm,
        /* Sugestões para a curadoria quando quem assina é o espólio/representante */
        String nomeRepresentanteCadastrado,
        String vinculoRepresentanteCadastrado,
        String nomeHerdeiroCadastrado,
        String parentescoHerdeiroCadastrado,
        /* Itens desta atleta oferecidos para licenciamento (só eles dependem do contrato) */
        int itensParaLicenciamento
) {
    public static ContratoAtletaDTO fromModel(Atleta a) {
        return fromModel(a, 0);
    }

    public static ContratoAtletaDTO fromModel(Atleta a, int itensParaLicenciamento) {
        Atleta.DadosEspolio espolio = a.getIndicacaoEspolio();
        return new ContratoAtletaDTO(
                a.getId(),
                a.getNome(),
                a.getCategoria(),
                a.statusContratoEfetivo(),
                notBlank(a.getContratoArquivoId()) || notBlank(a.getLinkContratoDigital()),
                a.getContratoEnviadoEm() != null ? a.getContratoEnviadoEm() : a.getDataAssinaturaContrato(),
                a.getContratoEnviadoPor(),
                a.getContratoGestaoHash(),
                a.getConferenciaContrato(),
                a.getTipoAssinaturaContrato(),
                a.getContratoSignatario(),
                a.getContratoNomeSignatario(),
                a.getContratoVinculoSignatario(),
                a.getContratoValidadoPor(),
                a.getContratoValidadoEm(),
                a.getMotivoRecusaContrato(),
                a.getContratoStatusBlockchain() == null ? StatusBlockchain.NAO_REGISTRADO : a.getContratoStatusBlockchain(),
                a.getContratoBlockchainTxId(),
                a.getContratoBlockchainExplorerUrl(),
                a.getContratoBlockchainRegistradoEm(),
                a.getNomeRepresentante(),
                a.getVinculoRepresentante(),
                espolio != null ? espolio.getNomeHerdeiro() : null,
                espolio != null ? espolio.getGrauParentesco() : null,
                itensParaLicenciamento
        );
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
