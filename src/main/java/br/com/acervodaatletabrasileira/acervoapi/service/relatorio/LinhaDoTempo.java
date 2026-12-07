package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import java.time.ZonedDateTime;
import java.util.List;

/** Marcos da seção Pioneiras em ordem cronológica, prontos para o PDF e a planilha. */
public record LinhaDoTempo(
        ZonedDateTime geradoEm,
        boolean incluiRascunhos,
        List<Marco> marcos
) {

    public record Marco(
            Integer ano,
            String dataTexto,
            String titulo,
            List<String> descricao,
            String atleta,
            String modalidade,
            String fonte,
            String linkFonte,
            String imagemUrl,
            String creditoImagem,
            boolean publicado
    ) {
        /** Década do marco, ex.: 1930. null quando o ano não foi informado. */
        public Integer decada() {
            return ano == null ? null : (ano / 10) * 10;
        }
    }

    public long atletas() {
        return marcos.stream().map(Marco::atleta).filter(a -> a != null && !a.isBlank()).distinct().count();
    }

    public long modalidades() {
        return marcos.stream().map(Marco::modalidade).filter(a -> a != null && !a.isBlank()).distinct().count();
    }
}
