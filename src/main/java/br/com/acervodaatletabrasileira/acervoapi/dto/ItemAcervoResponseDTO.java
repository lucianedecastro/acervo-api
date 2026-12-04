package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoItemAcervo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * DTO de resposta pública do acervo.
 * Usado para pesquisa histórica e vitrine de licenciamento.
 */
public record ItemAcervoResponseDTO(

        String id,

        // Conteúdo editorial
        String titulo,
        String descricao,
        String local,
        String dataOriginal,

        /**
         * Procedência do item (texto livre)
         */
        String procedencia,

        /**
         * Crédito autoral exibível publicamente
         */
        String creditoAutoral,

        /* =====================================================
           PESQUISA E MEMÓRIA (INCREMENTO)
           ===================================================== */
        /**
         * Fonte primária da pesquisa (ex: "Hemeroteca Digital")
         */
        String fontePesquisa,

        /**
         * Link para a fonte original (se houver)
         */
        String linkFontePesquisa,

        /**
         * Indica se a obra está em domínio público (Isenta de royalties)
         */
        Boolean dominioPublico,

        /* =====================================================
           TRANSPARÊNCIA BLOCKCHAIN (INCREMENTO)
           ===================================================== */
        /**
         * Hash da Transação (TxId) na rede.
         * O "Selo de Autenticidade" que o frontend vai linkar para o explorador de blocos.
         */
        String blockchainTxId,

        /**
         * Data em que o registro se tornou imutável.
         */
        Instant dataRegistroBlockchain,

        /**
         * Situação do selo: NAO_REGISTRADO, PENDENTE, REGISTRADO, FALHA_REGISTRO.
         */
        StatusBlockchain statusBlockchain,

        /**
         * SHA-256 do arquivo da foto selada.
         */
        String blockchainContentHash,

        /**
         * Hash gravado na transação (conferível pela fórmula pública).
         */
        String blockchainHashRegistrado,

        /**
         * publicId da foto cujo hash foi selado.
         */
        String blockchainFotoPublicId,

        /**
         * Rede e link público de conferência.
         */
        String blockchainRede,
        String blockchainExplorerUrl,

        // Tipificação e status
        TipoItemAcervo tipo,
        StatusItemAcervo status,

        /**
         * Informações de licenciamento (quando aplicável)
         */
        BigDecimal precoBaseLicenciamento,
        Boolean disponivelParaLicenciamento,

        /**
         * Indica se o item pertence ao memorial histórico
         */
        Boolean itemHistorico,

        // Relacionamentos
        String modalidadeId,
        List<String> atletasIds,

        /**
         * Fotos visíveis (preview / marca d’água)
         */
        List<FotoDTO> fotos,

        // Auditoria
        Instant criadoEm,
        Instant atualizadoEm
) {

    /**
     * Mapeamento único entidade -> DTO público.
     * Usado em toda resposta que expõe itens (listagens, detalhe e perfil da atleta),
     * para nunca devolver a entidade crua com campos internos.
     */
    public static ItemAcervoResponseDTO fromModel(ItemAcervo item) {
        return new ItemAcervoResponseDTO(
                item.getId(),
                item.getTitulo(),
                item.getDescricao(),
                item.getLocal(),
                item.getDataOriginal(),
                item.getProcedencia(),
                item.getCreditoAutoral(),
                item.getFontePesquisa(),
                item.getLinkFontePesquisa(),
                item.getDominioPublico(),
                item.getBlockchainTxId(),
                item.getDataRegistroBlockchain(),
                item.getStatusBlockchain(),
                item.getBlockchainContentHash(),
                item.getBlockchainHashRegistrado(),
                item.getBlockchainFotoPublicId(),
                item.getBlockchainRede(),
                item.getBlockchainExplorerUrl(),
                item.getTipo(),
                item.getStatus(),
                item.getPrecoBaseLicenciamento(),
                item.getDisponivelParaLicenciamento(),
                item.getItemHistorico(),
                item.getModalidadeId(),
                item.getAtletasIds(),
                item.getFotos() == null ? List.of()
                        : item.getFotos().stream().map(FotoDTO::fromAcervo).toList(),
                item.getCriadoEm(),
                item.getAtualizadoEm()
        );
    }
}
