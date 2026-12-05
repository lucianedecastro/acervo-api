package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.time.Instant;
import java.util.List;

/** Página pública de download do original licenciado (acesso pelo link do e-mail). */
public record DownloadLicencaDTO(
        String itemTitulo,
        String nomeLicenciado,
        String tipoUso,
        Instant validoAte,
        Instant downloadExpiraEm,
        String blockchainTxId,
        List<Arquivo> arquivos
) {
    public record Arquivo(String nome, String url) {}
}
