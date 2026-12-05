package br.com.acervodaatletabrasileira.acervoapi.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Serviço responsável pelo upload e gerenciamento de arquivos no Cloudinary.
 * Integrado ao fluxo reativo (WebFlux) do Acervo da Atleta Brasileira.
 */
@Service
public class CloudinaryService {

    private final Cloudinary cloudinary;

    /**
     * ALINHAMENTO: Agora o construtor recebe o Bean 'Cloudinary'
     * vindo do CloudinaryConfig. Não precisamos mais da @Value aqui,
     * pois a configuração centralizou isso.
     */
    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    /**
     * Faz upload de uma imagem para o Cloudinary de forma reativa.
     */
    public Mono<Map<String, Object>> uploadImagem(FilePart file, String folder) {
        return file.content()
                .reduce(new ByteArrayOutputStream(), (baos, dataBuffer) -> {
                    try {
                        byte[] bytes = new byte[dataBuffer.readableByteCount()];
                        dataBuffer.read(bytes);
                        baos.write(bytes);
                    } catch (IOException e) {
                        throw new RuntimeException("Erro ao processar o fluxo de bytes do arquivo", e);
                    }
                    return baos;
                })
                .map(ByteArrayOutputStream::toByteArray)
                .flatMap(bytes ->
                        Mono.fromCallable(() -> {
                            Map<?, ?> uploadResult = cloudinary.uploader().upload(
                                    bytes,
                                    ObjectUtils.asMap(
                                            "folder", "acervo/" + folder,
                                            "resource_type", "auto"
                                    )
                            );

                            if (uploadResult == null || uploadResult.get("public_id") == null) {
                                throw new RuntimeException("Falha na comunicação com Cloudinary. Verifique as chaves.");
                            }

                            return Map.of(
                                    "publicId", uploadResult.get("public_id"),
                                    "version", uploadResult.get("version"),
                                    "url", uploadResult.get("secure_url")
                            );
                        }).subscribeOn(Schedulers.boundedElastic())
                );
    }

    /**
     * Remove uma imagem do Cloudinary pelo Public ID.
     */
    public Mono<Void> deleteImagem(String publicId) {
        return Mono.<Void>fromRunnable(() -> {
            try {
                cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            } catch (IOException e) {
                throw new RuntimeException("Erro ao deletar imagem no Cloudinary", e);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /* ==========================
       UTIL (Validação de Existência)
       ========================== */

    public Mono<Boolean> resourceExists(String publicId) {
        return Mono.fromCallable(() -> {
                    try {
                        cloudinary.api().resource(publicId, ObjectUtils.emptyMap());
                        return true;
                    } catch (Exception e) {
                        return false;
                    }
                })
                .subscribeOn(Schedulers.boundedElastic());
    }

    /* ==========================
       UTIL (URL PROTEGIDA COM WATERMARK)
       ========================== */

    public String gerarUrlProtegidaComWatermark(String publicId) {
        return cloudinary.url()
                .transformation(
                        new com.cloudinary.Transformation()
                                .width(1200)
                                .crop("limit")
                                .overlay("acervo:watermark_acervo")
                                .gravity("center")
                                .opacity(40)
                                .flags("layer_apply")
                )
                .secure(true)
                .generate(publicId);
    }

    /* ==========================
       DOWNLOAD DO ORIGINAL (LICENCIAMENTO PAGO)
       ========================== */

    /**
     * Link assinado e temporário para baixar o arquivo original, sem marca
     * d'água. Usa a API de download do Cloudinary (assinatura com o api_secret
     * e expires_at), então o link deixa de funcionar depois da validade.
     *
     * @param nomeArquivo nome original (usado para descobrir a extensão)
     */
    public String gerarLinkDownloadOriginal(String publicId, String nomeArquivo, Duration validade) {
        String formato = extensao(nomeArquivo);
        Map<String, Object> opcoes = new HashMap<>();
        opcoes.put("type", "upload");
        opcoes.put("attachment", true);
        opcoes.put("expires_at", Instant.now().plus(validade).getEpochSecond());
        try {
            return cloudinary.privateDownload(publicId, formato, opcoes);
        } catch (Exception e) {
            throw new IllegalStateException("Não foi possível gerar o link de download do original", e);
        }
    }

    static String extensao(String nomeArquivo) {
        if (nomeArquivo != null) {
            int ponto = nomeArquivo.lastIndexOf('.');
            if (ponto > 0 && ponto < nomeArquivo.length() - 1) {
                String ext = nomeArquivo.substring(ponto + 1).toLowerCase();
                if (ext.matches("[a-z0-9]{2,5}")) return ext;
            }
        }
        return "jpg";
    }
}
