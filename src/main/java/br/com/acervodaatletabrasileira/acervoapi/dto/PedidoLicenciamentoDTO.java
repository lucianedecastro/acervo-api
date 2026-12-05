package br.com.acervodaatletabrasileira.acervoapi.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Pedido de licenciamento feito pelo site (botão "Solicitar original").
 * Não gera cobrança: a curadoria analisa e, se aprovar, envia o link de pagamento.
 */
public record PedidoLicenciamentoDTO(
        @NotBlank String itemAcervoId,
        @NotBlank @Size(max = 160) String nome,
        @NotBlank @Size(max = 20) String documento,
        @NotBlank @Email @Size(max = 160) String email,
        @Size(max = 30) String telefone,
        /** EDITORIAL, EDUCATIVO, PESQUISA, INSTITUCIONAL ou COMERCIAL */
        @NotBlank @Size(max = 40) String tipoUso,
        @NotBlank @Size(max = 1500) String descricaoUso,
        @AssertTrue(message = "É preciso aceitar os termos para enviar o pedido") Boolean aceiteTermos,
        /** Campo invisível no formulário: robôs preenchem, pessoas não. */
        String site
) {}
