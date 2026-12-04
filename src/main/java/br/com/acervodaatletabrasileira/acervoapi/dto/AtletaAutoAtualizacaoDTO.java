package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.TipoChavePix;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * O que a própria atleta logada pode alterar no seu perfil (PUT /atletas/me).
 *
 * Fica de fora tudo que é decidido pela curadoria ou é credencial:
 * nome civil, CPF, e-mail, senha, categoria, status, contrato e comissão.
 * Campos desconhecidos são ignorados, então mandar o formulário inteiro não altera nada indevido.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AtletaAutoAtualizacaoDTO(
        @Size(max = 150) String nomeSocial,
        @Size(max = 20000) String biografia,
        List<String> modalidades,

        @Size(max = 150) String nomeRepresentante,
        @Size(max = 14) String cpfRepresentante,
        @Size(max = 100) String vinculoRepresentante,

        @Size(max = 500) String dadosContato,

        TipoChavePix tipoChavePix,
        @Size(max = 150) String chavePix,
        @Size(max = 100) String banco,
        @Size(max = 20) String agencia,
        @Size(max = 30) String conta,
        @Size(max = 30) String tipoConta
) {}
