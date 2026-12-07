package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;

import java.time.Instant;
import java.util.List;

/**
 * Marco pioneiro como sai da API: dados do marco, a atleta (só dados públicos)
 * e, no detalhe, os itens do acervo públicos que o documentam.
 */
public record MarcoPioneiroDTO(
        String id,
        String titulo,
        String descricao,
        Integer ano,
        String dataTexto,
        String modalidadeId,
        List<String> itensAcervoIds,
        String fontePesquisa,
        String linkFontePesquisa,
        String imagemUrl,
        /** Legenda e crédito da imagem exibida (do marco ou, sem ela, da foto da atleta) */
        String imagemLegenda,
        String imagemCredito,
        /** Valores gravados no marco, para o formulário da curadoria */
        String legendaImagem,
        String creditoImagem,
        MarcoPioneiro.Status status,
        AtletaResumo atleta,
        List<ItemAcervoResponseDTO> itens,
        Instant criadoEm,
        Instant atualizadoEm
) {

    /** O mínimo da atleta para o cartão da linha do tempo e o link ao perfil. */
    public record AtletaResumo(String id, String nome, String nomeSocial, String slug, String fotoUrl) {}
}
