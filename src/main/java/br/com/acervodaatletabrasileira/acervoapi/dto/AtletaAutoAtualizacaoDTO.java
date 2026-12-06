package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import jakarta.validation.Valid;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.TipoChavePix;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * O que a própria atleta logada pode alterar no seu perfil (PUT /atletas/me).
 *
 * Fica de fora tudo que é decidido pela curadoria ou é credencial:
 * nome civil, CPF, e-mail, senha, categoria, status, contrato e comissão.
 * Limites folgados de propósito: dados gravados pelo admin (sem limite)
 * não podem impedir a atleta de salvar o próprio perfil.
 * Campos desconhecidos são ignorados, então mandar o formulário inteiro não altera nada indevido.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AtletaAutoAtualizacaoDTO(
        @Size(max = 200) String nomeSocial,
        @Size(max = 100000) String biografia,
        List<String> modalidades,

        @Size(max = 200) String nomeRepresentante,
        @Size(max = 20) String cpfRepresentante,
        @Size(max = 100) String vinculoRepresentante,

        @Size(max = 2000) String dadosContato,

        TipoChavePix tipoChavePix,
        @Size(max = 200) String chavePix,
        @Size(max = 100) String banco,
        @Size(max = 30) String agencia,
        @Size(max = 40) String conta,
        @Size(max = 40) String tipoConta,
        /** Cidade natal. Nulo mantém; sem estado ou cidade apaga. */
        @Valid LocalAtleta naturalidade
) {}
