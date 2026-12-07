package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPublicoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.FotoPerfilPublicaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoPerfilAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.MarcoPioneiroRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Seção Pioneiras: marcos ("primeiras vezes") de atletas do acervo.
 *
 * Regras de visibilidade pública:
 * - o marco precisa estar PUBLICADO;
 * - a atleta precisa existir e estar publicável (mesma regra do perfil público);
 * - no detalhe, só entram itens do acervo com status público.
 */
@Service
public class MarcoPioneiroService {

    private final MarcoPioneiroRepository repository;
    private final AtletaRepository atletaRepository;
    private final ItemAcervoRepository itemRepository;
    private final CloudinaryService cloudinaryService;

    public MarcoPioneiroService(MarcoPioneiroRepository repository,
                                AtletaRepository atletaRepository,
                                ItemAcervoRepository itemRepository,
                                CloudinaryService cloudinaryService) {
        this.repository = repository;
        this.atletaRepository = atletaRepository;
        this.itemRepository = itemRepository;
        this.cloudinaryService = cloudinaryService;
    }

    /* ==========================
       PÚBLICO
       ========================== */

    /** Linha do tempo: marcos publicados, em ordem cronológica. Filtros opcionais. */
    public Flux<MarcoPioneiroDTO> listarPublicados(String modalidadeId, String atletaId) {
        Flux<MarcoPioneiro> marcos = atletaId != null && !atletaId.isBlank()
                ? repository.findByAtletaIdAndStatusOrderByAnoAsc(atletaId, MarcoPioneiro.Status.PUBLICADO)
                : repository.findByStatusOrderByAnoAsc(MarcoPioneiro.Status.PUBLICADO);

        if (modalidadeId != null && !modalidadeId.isBlank()) {
            marcos = marcos.filter(m -> modalidadeId.equals(m.getModalidadeId()));
        }

        // concatMap mantém a ordem cronológica
        return marcos.concatMap(m -> atletaPublica(m.getAtletaId())
                .map(atleta -> toDTO(m, atleta, null)));
    }

    public Mono<MarcoPioneiroDTO> buscarPublicado(String id) {
        return repository.findById(id)
                .filter(m -> m.getStatus() == MarcoPioneiro.Status.PUBLICADO)
                .flatMap(m -> atletaPublica(m.getAtletaId())
                        .flatMap(atleta -> itensPublicos(m)
                                .map(itens -> toDTO(m, atleta, itens))));
    }

    /* ==========================
       ADMIN
       ========================== */

    public Flux<MarcoPioneiroDTO> listarTodos() {
        return repository.findAllByOrderByAnoAsc()
                .concatMap(m -> atletaRepository.findById(m.getAtletaId() == null ? "" : m.getAtletaId())
                        .map(atleta -> toDTO(m, atleta, null))
                        .defaultIfEmpty(toDTO(m, null, null)));
    }

    public Mono<MarcoPioneiroDTO> buscarAdmin(String id) {
        return repository.findById(id)
                .flatMap(m -> atletaRepository.findById(m.getAtletaId() == null ? "" : m.getAtletaId())
                        .map(atleta -> toDTO(m, atleta, null))
                        .defaultIfEmpty(toDTO(m, null, null)));
    }

    public Mono<MarcoPioneiroDTO> criar(MarcoPioneiroFormDTO dto) {
        return exigirAtleta(dto.atletaId())
                .flatMap(atleta -> {
                    MarcoPioneiro m = new MarcoPioneiro();
                    preencher(m, dto);
                    m.setCriadoEm(Instant.now());
                    m.setAtualizadoEm(Instant.now());
                    return repository.save(m).map(salvo -> toDTO(salvo, atleta, null));
                });
    }

    public Mono<MarcoPioneiroDTO> atualizar(String id, MarcoPioneiroFormDTO dto) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Marco não encontrado")))
                .flatMap(m -> exigirAtleta(dto.atletaId())
                        .flatMap(atleta -> {
                            preencher(m, dto);
                            m.setAtualizadoEm(Instant.now());
                            return repository.save(m).map(salvo -> toDTO(salvo, atleta, null));
                        }));
    }

    public Mono<Void> deletar(String id) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Marco não encontrado")))
                .flatMap(repository::delete);
    }

    public Mono<MarcoPioneiroDTO> enviarImagem(String id, FilePart file) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Marco não encontrado")))
                .flatMap(m -> cloudinaryService.uploadImagem(file, "pioneiras/" + id)
                        .flatMap((Map<String, Object> resultado) -> {
                            m.setImagem(new FotoPerfilAtleta(
                                    (String) resultado.get("publicId"),
                                    (String) resultado.get("url"),
                                    file.filename(),
                                    Instant.now(),
                                    null,
                                    null,
                                    true));
                            m.setAtualizadoEm(Instant.now());
                            return repository.save(m);
                        }))
                .flatMap(salvo -> buscarAdmin(salvo.getId()));
    }

    /* ==========================
       AUXILIARES
       ========================== */

    private Mono<Atleta> atletaPublica(String atletaId) {
        if (atletaId == null || atletaId.isBlank()) return Mono.empty();
        return atletaRepository.findById(atletaId).filter(AtletaService::isPublicavel);
    }

    private Mono<Atleta> exigirAtleta(String atletaId) {
        if (atletaId == null || atletaId.isBlank()) {
            return Mono.error(new IllegalArgumentException("Selecione a atleta do marco"));
        }
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")));
    }

    private Mono<List<ItemAcervoResponseDTO>> itensPublicos(MarcoPioneiro m) {
        if (m.getItensAcervoIds() == null || m.getItensAcervoIds().isEmpty()) {
            return Mono.just(List.of());
        }
        return itemRepository.findAllById(m.getItensAcervoIds())
                .filter(item -> item.getStatus() != null
                        && StatusItemAcervo.statusPublicos().contains(item.getStatus()))
                .map(ItemAcervoResponseDTO::fromModel)
                .collectList();
    }

    private static void preencher(MarcoPioneiro m, MarcoPioneiroFormDTO dto) {
        m.setTitulo(dto.titulo().trim());
        m.setDescricao(dto.descricao());
        m.setAno(dto.ano());
        m.setDataTexto(vazioParaNull(dto.dataTexto()));
        m.setAtletaId(dto.atletaId());
        m.setModalidadeId(vazioParaNull(dto.modalidadeId()));
        m.setItensAcervoIds(dto.itensAcervoIds() == null ? new ArrayList<>() : new ArrayList<>(dto.itensAcervoIds()));
        m.setFontePesquisa(vazioParaNull(dto.fontePesquisa()));
        m.setLinkFontePesquisa(vazioParaNull(dto.linkFontePesquisa()));
        m.setLegendaImagem(vazioParaNull(dto.legendaImagem()));
        m.setCreditoImagem(vazioParaNull(dto.creditoImagem()));
        m.setStatus(dto.status() != null ? dto.status() : MarcoPioneiro.Status.RASCUNHO);
    }

    private static String vazioParaNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    static MarcoPioneiroDTO toDTO(MarcoPioneiro m, Atleta atleta, List<ItemAcervoResponseDTO> itens) {
        MarcoPioneiroDTO.AtletaResumo resumo = null;
        String fotoAtleta = null;
        String legendaAtleta = null;
        String creditoAtleta = null;
        if (atleta != null) {
            AtletaPublicoDTO pub = AtletaPublicoDTO.fromModel(atleta);
            fotoAtleta = pub.fotoDestaqueUrl() != null ? pub.fotoDestaqueUrl()
                    : pub.fotoPerfil() != null ? pub.fotoPerfil().url() : null;
            FotoPerfilPublicaDTO fonte = pub.fotoDestaqueUrl() != null ? pub.fotoDestaque() : pub.fotoPerfil();
            if (fonte != null) {
                legendaAtleta = fonte.legenda();
                creditoAtleta = fonte.credito();
            }
            resumo = new MarcoPioneiroDTO.AtletaResumo(
                    atleta.getId(), atleta.getNome(), atleta.getNomeSocial(), atleta.getSlug(), fotoAtleta);
        }
        boolean imagemPropria = m.getImagem() != null && m.getImagem().getUrl() != null;
        String imagemUrl = imagemPropria ? m.getImagem().getUrl() : fotoAtleta;
        String imagemLegenda = imagemPropria ? m.getLegendaImagem() : legendaAtleta;
        String imagemCredito = imagemPropria ? m.getCreditoImagem() : creditoAtleta;

        return new MarcoPioneiroDTO(
                m.getId(),
                m.getTitulo(),
                m.getDescricao(),
                m.getAno(),
                m.getDataTexto(),
                m.getModalidadeId(),
                m.getItensAcervoIds(),
                m.getFontePesquisa(),
                m.getLinkFontePesquisa(),
                imagemUrl,
                imagemLegenda,
                imagemCredito,
                m.getLegendaImagem(),
                m.getCreditoImagem(),
                m.getStatus(),
                resumo,
                itens,
                m.getCriadoEm(),
                m.getAtualizadoEm()
        );
    }
}
