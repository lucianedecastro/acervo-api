package br.com.acervodaatletabrasileira.acervoapi.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.UUID;

/**
 * Guarda os PDFs de contrato no Cloudinary como arquivos PRIVADOS (type=private):
 * não há link público; cada consulta gera um link temporário assinado.
 */
@Service
public class ArmazenamentoContratoService {

    /** Validade do link de download gerado para a curadoria ou para a atleta. */
    static final long VALIDADE_LINK_SEGUNDOS = 10 * 60;

    private final Cloudinary cloudinary;

    public ArmazenamentoContratoService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    /** Envia o PDF e devolve o public_id privado. */
    public Mono<String> guardar(byte[] pdf, String atletaId) {
        String publicId = "acervo/contratos/" + atletaId + "/" + UUID.randomUUID() + ".pdf";
        return Mono.fromCallable(() -> {
            cloudinary.uploader().upload(pdf, ObjectUtils.asMap(
                    "public_id", publicId,
                    "resource_type", "raw",
                    "type", "private"
            ));
            return publicId;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /** Link temporário (10 min) para baixar o PDF privado. */
    public String linkTemporario(String publicId) {
        try {
            return cloudinary.privateDownload(publicId, "", ObjectUtils.asMap(
                    "resource_type", "raw",
                    "type", "private",
                    "expires_at", Instant.now().getEpochSecond() + VALIDADE_LINK_SEGUNDOS
            ));
        } catch (Exception e) {
            throw new IllegalStateException("Não foi possível gerar o link do contrato", e);
        }
    }
}
