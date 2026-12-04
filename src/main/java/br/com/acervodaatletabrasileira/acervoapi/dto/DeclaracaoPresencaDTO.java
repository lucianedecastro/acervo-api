package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.PresencaImagem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Quem aparece no item. Pessoas sem id são novas; as que sumirem da lista saem do item. */
public record DeclaracaoPresencaDTO(
        @NotNull(message = "Informe quem aparece na imagem") PresencaImagem presencaImagem,
        @Valid @Size(max = 60) List<PessoaDeclarada> pessoas
) {
    public record PessoaDeclarada(
            String id,
            @Size(max = 200) String nome,
            String atletaId,
            Boolean identificada
    ) {}
}
