package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Criação e edição de marco pioneiro pela curadoria. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MarcoPioneiroFormDTO(
        @NotBlank @Size(max = 200) String titulo,
        @Size(max = 20000) String descricao,
        @NotNull @Min(1800) @Max(2100) Integer ano,
        @Size(max = 100) String dataTexto,
        @NotBlank(message = "Selecione a atleta") String atletaId,
        String modalidadeId,
        List<String> itensAcervoIds,
        @Size(max = 300) String fontePesquisa,
        @Size(max = 500) String linkFontePesquisa,
        @Size(max = 600, message = "A legenda pode ter até 600 caracteres") String legendaImagem,
        @Size(max = 300, message = "O crédito pode ter até 300 caracteres") String creditoImagem,
        MarcoPioneiro.Status status
) {}
