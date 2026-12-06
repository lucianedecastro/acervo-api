package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import java.time.ZonedDateTime;
import java.util.List;

/**
 * Números do acervo para o relatório quantitativo (PDF e Excel).
 * Conta as atletas com perfil público: ficam de fora cadastros
 * aguardando aprovação ou recusados pela curadoria.
 */
public record PanoramaAcervo(
        ZonedDateTime geradoEm,
        long totalAtletas,
        long atletasComCidadeNatal,
        long atletasComModalidade,
        long estadosRepresentados,
        long cidadesRepresentadas,
        long modalidadesRepresentadas,
        long modalidadesNoAcervo,
        long itensPublicos,
        long marcosPublicados,
        long atletasNaSecaoPioneiras,
        List<Contagem> porCategoria,
        List<Contagem> porRegiao,
        List<Contagem> porEstado,
        List<String> estadosSemAtletas,
        List<Contagem> porModalidade,
        List<Contagem> porCidade,
        List<Contagem> itensPorTipo,
        List<AtletaLinha> atletas
) {

    /** Uma linha de contagem: código opcional (ex.: "SC"), rótulo, quantidade e % sobre a base. */
    public record Contagem(String codigo, String rotulo, long quantidade, double percentual) {}

    /** Atleta na aba de dados da planilha. */
    public record AtletaLinha(
            String nome,
            String modalidades,
            String uf,
            String estado,
            String regiao,
            String cidade,
            String categoria,
            boolean naSecaoPioneiras
    ) {}
}
