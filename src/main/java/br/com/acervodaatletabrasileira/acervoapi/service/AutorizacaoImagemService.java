package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AutorizacaoImagemDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DecisaoAutorizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DeclaracaoPresencaDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.PessoaNaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.PresencaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusAutorizacaoImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoDecisao;
import br.com.acervodaatletabrasileira.acervoapi.model.UsoAutorizadoImagem;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.text.Normalizer;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Autorização das OUTRAS pessoas que aparecem num item do acervo.
 *
 * Regra (Luciane, 2026-12-04): só pesa para licenciar. Memória e pesquisa seguem abertas.
 * - Sem autorização de todas as pessoas da imagem, o item só pode ser licenciado
 *   para uso editorial, educativo, de pesquisa ou cultural.
 * - Uso comercial exige termo de anuência (gov.br/e-CPF) de cada pessoa, conferido
 *   pela curadoria. Pessoa não identificada nunca autoriza, então o item fica editorial.
 * - Recusa é registrada e respeitada; quem autorizou pode revogar para licenças futuras.
 */
@Service
@Slf4j
public class AutorizacaoImagemService {

    static final String NAO_IDENTIFICADA = "Pessoa não identificada";

    private final ItemAcervoRepository itemRepository;
    private final AtletaRepository atletaRepository;
    private final ArmazenamentoContratoService armazenamento;
    private final ConferenciaAssinaturaService conferencia;
    private final GovernancaService governancaService;

    public AutorizacaoImagemService(ItemAcervoRepository itemRepository,
                                    AtletaRepository atletaRepository,
                                    ArmazenamentoContratoService armazenamento,
                                    ConferenciaAssinaturaService conferencia,
                                    GovernancaService governancaService) {
        this.itemRepository = itemRepository;
        this.atletaRepository = atletaRepository;
        this.armazenamento = armazenamento;
        this.conferencia = conferencia;
        this.governancaService = governancaService;
    }

    /* =====================================================
       REGRA DE LICENCIAMENTO
       ===================================================== */

    /** Publicidade, produto, propaganda: o que exige autorização de todas as pessoas. */
    public static boolean usoComercial(String tipoUso) {
        if (tipoUso == null) return false;
        String t = Normalizer.normalize(tipoUso, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
        return t.contains("COMERC") || t.contains("PUBLICID") || t.contains("PUBLICIT") || t.contains("PROPAGAND");
    }

    public static boolean usoComercialLiberado(ItemAcervo item) {
        return motivoBloqueioComercial(item) == null;
    }

    /** null quando o uso comercial está liberado; senão, o que falta, em linguagem simples. */
    public static String motivoBloqueioComercial(ItemAcervo item) {
        PresencaImagem presenca = item.getPresencaImagem();
        if (presenca == null) {
            return "Falta informar quem aparece na imagem";
        }
        if (presenca == PresencaImagem.SO_TITULAR) return null;

        List<PessoaNaImagem> pessoas = pessoas(item);
        if (pessoas.isEmpty()) {
            return presenca == PresencaImagem.NAO_IDENTIFICADAS
                    ? "Há pessoas não identificadas na imagem"
                    : "Falta listar as outras pessoas da imagem";
        }
        if (pessoas.stream().anyMatch(p -> !p.estaIdentificada())) {
            return "Há pessoas não identificadas na imagem";
        }
        long faltam = pessoas.stream().filter(p -> !p.autoriza(UsoAutorizadoImagem.COMERCIAL)).count();
        if (faltam > 0) {
            return faltam == 1
                    ? "Falta a autorização de uso comercial de 1 pessoa da imagem"
                    : "Faltam as autorizações de uso comercial de " + faltam + " pessoas da imagem";
        }
        return null;
    }

    /** Usado na simulação e na cobrança: barra uso comercial sem as autorizações. */
    public static void exigirAutorizacoesSeComercial(ItemAcervo item, String tipoUso) {
        if (!usoComercial(tipoUso)) return;
        String motivo = motivoBloqueioComercial(item);
        if (motivo != null) {
            throw new IllegalStateException("Uso comercial bloqueado: " + motivo.toLowerCase(Locale.ROOT)
                    + ". Este item pode ser licenciado para uso editorial, educativo ou de pesquisa.");
        }
    }

    /* =====================================================
       CONSULTAS
       ===================================================== */

    /**
     * Curadoria: todos os itens não arquivados, memória inclusive (Luciane, 2026-12-06: as pessoas da
     * imagem têm direitos também sobre o memorial). Nada aqui esconde um item do público: só registra.
     * Termos aguardando conferência primeiro, depois o que ainda bloqueia o comercial.
     */
    public Flux<AutorizacaoImagemDTO> listarAdmin() {
        return comAtletas(itemRepository.findAll().filter(AutorizacaoImagemService::ativo))
                .sort(Comparator.comparingInt((AutorizacaoImagemDTO d) -> d.aguardandoValidacao() > 0 ? 0 : 1)
                        .thenComparing(AutorizacaoImagemDTO::usoComercialLiberado)
                        .thenComparing(d -> Objects.toString(d.titulo(), ""), String.CASE_INSENSITIVE_ORDER));
    }

    public Flux<AutorizacaoImagemDTO> listarDaAtleta(String atletaId) {
        return comAtletas(itemRepository.findByAtletasIdsContaining(atletaId).filter(AutorizacaoImagemService::ativo))
                .sort(Comparator.comparing(d -> Objects.toString(d.titulo(), ""), String.CASE_INSENSITIVE_ORDER));
    }

    private Flux<AutorizacaoImagemDTO> comAtletas(Flux<ItemAcervo> itens) {
        return itens.collectList().flatMapMany(lista -> {
            Set<String> ids = lista.stream().flatMap(i -> pessoas(i).stream())
                    .map(PessoaNaImagem::getAtletaId).filter(Objects::nonNull).collect(Collectors.toSet());
            Mono<Set<String>> existentes = ids.isEmpty() ? Mono.just(Set.of())
                    : atletaRepository.findAllById(ids).map(Atleta::getId).collect(Collectors.toSet());
            return existentes.flatMapMany(ex -> Flux.fromIterable(lista).map(i -> AutorizacaoImagemDTO.fromModel(i, ex)));
        });
    }

    public Mono<AutorizacaoImagemDTO> situacao(String itemId) {
        return comAtletas(buscar(itemId).flux()).single();
    }

    /** Situação de um item; com atletaTitularId, só se o item for dela. */
    public Mono<AutorizacaoImagemDTO> situacao(String itemId, String atletaTitularId) {
        return buscarDaTitular(itemId, atletaTitularId).flatMap(item -> situacao(item.getId()));
    }

    static boolean ativo(ItemAcervo item) {
        return item.getStatus() != StatusItemAcervo.ARQUIVADO;
    }

    /* =====================================================
       DECLARAR QUEM APARECE
       ===================================================== */

    /**
     * @param atletaTitularId atleta logada (confere que o item é dela); null quando é a curadoria.
     */
    public Mono<AutorizacaoImagemDTO> declarar(String itemId, DeclaracaoPresencaDTO dto,
                                               String atletaTitularId, String responsavel) {
        return buscarDaTitular(itemId, atletaTitularId)
                .flatMap(item -> validarAtletasCitadas(dto).flatMap(nomes -> {
                    aplicarDeclaracao(item, dto, nomes);
                    item.setAtualizadoEm(Instant.now());
                    return itemRepository.save(item);
                }))
                .flatMap(item -> registrar(item, "PRESENCA_IMAGEM_DECLARADA",
                        "Presença: " + item.getPresencaImagem() + ", " + pessoas(item).size() + " pessoa(s) listada(s).",
                        responsavel, atletaTitularId))
                .flatMap(item -> situacao(item.getId()));
    }

    /** Nome de cada atleta citada; erro se alguma não existir. */
    private Mono<Map<String, String>> validarAtletasCitadas(DeclaracaoPresencaDTO dto) {
        Set<String> ids = dto.pessoas() == null ? Set.of() : dto.pessoas().stream()
                .map(DeclaracaoPresencaDTO.PessoaDeclarada::atletaId)
                .filter(AutorizacaoImagemService::notBlank).collect(Collectors.toSet());
        if (ids.isEmpty()) return Mono.just(Map.of());
        return atletaRepository.findAllById(ids)
                .collectMap(Atleta::getId, a -> Objects.toString(a.getNome(), ""))
                .flatMap(nomes -> nomes.keySet().containsAll(ids) ? Mono.just(nomes)
                        : Mono.error(new IllegalArgumentException("Uma das atletas citadas não está cadastrada")));
    }

    static void aplicarDeclaracao(ItemAcervo item, DeclaracaoPresencaDTO dto, Map<String, String> nomesAtletas) {
        PresencaImagem presenca = dto.presencaImagem();
        List<DeclaracaoPresencaDTO.PessoaDeclarada> declaradas =
                presenca == PresencaImagem.SO_TITULAR || dto.pessoas() == null ? List.of() : dto.pessoas();

        if ((presenca == PresencaImagem.OUTRAS_IDENTIFICADAS || presenca == PresencaImagem.COLETIVA)
                && declaradas.isEmpty()) {
            throw new IllegalArgumentException("Liste as outras pessoas que aparecem na imagem");
        }

        Map<String, PessoaNaImagem> atuais = pessoas(item).stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.toMap(PessoaNaImagem::getId, p -> p, (a, b) -> a, LinkedHashMap::new));

        List<PessoaNaImagem> novas = new ArrayList<>();
        for (DeclaracaoPresencaDTO.PessoaDeclarada d : declaradas) {
            boolean identificada = !Boolean.FALSE.equals(d.identificada());
            String atletaId = identificada && notBlank(d.atletaId()) ? d.atletaId().trim() : null;
            String nome = !identificada ? NAO_IDENTIFICADA
                    : notBlank(d.nome()) ? d.nome().trim()
                    : atletaId != null ? nomesAtletas.get(atletaId) : null;
            if (!notBlank(nome)) {
                throw new IllegalArgumentException("Informe o nome de cada pessoa identificada");
            }

            PessoaNaImagem anterior = d.id() == null ? null : atuais.get(d.id());
            // Mesma pessoa (mesmo nome e mesma atleta): mantém termo e decisão.
            if (anterior != null && anterior.estaIdentificada() == identificada
                    && Objects.equals(anterior.getAtletaId(), atletaId)
                    && anterior.getNome().equalsIgnoreCase(nome)) {
                novas.add(anterior);
                continue;
            }
            PessoaNaImagem p = new PessoaNaImagem();
            p.setId(UUID.randomUUID().toString());
            p.setNome(nome);
            p.setAtletaId(atletaId);
            p.setIdentificada(identificada);
            p.setStatus(StatusAutorizacaoImagem.PENDENTE);
            novas.add(p);
        }

        item.setPresencaImagem(presenca);
        item.setPessoasNaImagem(novas);
    }

    /* =====================================================
       TERMO DE ANUÊNCIA
       ===================================================== */

    public Mono<AutorizacaoImagemDTO> enviarTermo(String itemId, String pessoaId, FilePart arquivo,
                                                  String atletaTitularId, String enviadoPor) {
        return buscarDaTitular(itemId, atletaTitularId)
                .flatMap(item -> ContratoAtletaService.lerPdf(arquivo)
                        .flatMap(pdf -> registrarTermo(item, pessoaId, pdf, atletaTitularId != null, enviadoPor)))
                .flatMap(item -> registrar(item, "ANUENCIA_IMAGEM_ENVIADA",
                        "Termo de anuência recebido para " + pessoa(item, pessoaId).getNome() + ".",
                        enviadoPor, atletaTitularId))
                .flatMap(item -> situacao(item.getId()));
    }

    Mono<ItemAcervo> registrarTermo(ItemAcervo item, String pessoaId, byte[] pdf,
                                    boolean pelaAtleta, String enviadoPor) {
        PessoaNaImagem p = pessoa(item, pessoaId);
        if (!p.estaIdentificada()) {
            return Mono.error(new IllegalStateException("Pessoa não identificada não tem como assinar o termo."));
        }
        if (pelaAtleta && p.statusEfetivo() == StatusAutorizacaoImagem.AUTORIZADA) {
            return Mono.error(new IllegalStateException(
                    "Esta autorização já foi conferida. Para trocar o termo, fale com a curadoria."));
        }
        if (!ContratoAtletaService.ehPdf(pdf)) {
            return Mono.error(new IllegalArgumentException("Envie o termo assinado em PDF."));
        }
        Atleta.ConferenciaAssinatura resultado = conferencia.conferir(pdf);
        String hash = ContratoAtletaService.sha256(pdf);

        return armazenamento.guardar(pdf, "anuencias/" + item.getId())
                .flatMap(publicId -> {
                    Instant agora = Instant.now();
                    p.setTermoArquivoId(publicId);
                    p.setTermoHash(hash);
                    p.setConferencia(resultado);
                    p.setTermoEnviadoEm(agora);
                    p.setTermoEnviadoPor(enviadoPor);
                    p.setStatus(StatusAutorizacaoImagem.AGUARDANDO_VALIDACAO);
                    limparDecisao(p);
                    item.setAtualizadoEm(agora);
                    return itemRepository.save(item);
                });
    }

    public Mono<String> linkTermo(String itemId, String pessoaId, String atletaTitularId) {
        return buscarDaTitular(itemId, atletaTitularId).map(item -> {
            PessoaNaImagem p = pessoa(item, pessoaId);
            if (!notBlank(p.getTermoArquivoId())) {
                throw new IllegalArgumentException("Nenhum termo enviado para esta pessoa");
            }
            return armazenamento.linkTemporario(p.getTermoArquivoId());
        });
    }

    /* =====================================================
       DECISÃO DA CURADORIA
       ===================================================== */

    public Mono<AutorizacaoImagemDTO> decidir(String itemId, String pessoaId, DecisaoAutorizacaoDTO dto,
                                              String responsavel) {
        return buscar(itemId)
                .flatMap(item -> {
                    String justificativa = aplicarDecisao(pessoa(item, pessoaId), dto, responsavel);
                    item.setAtualizadoEm(Instant.now());
                    return itemRepository.save(item)
                            .flatMap(salvo -> registrar(salvo, "ANUENCIA_IMAGEM_" + dto.decisao(),
                                    justificativa, responsavel, null));
                })
                .flatMap(item -> situacao(item.getId()));
    }

    static String aplicarDecisao(PessoaNaImagem p, DecisaoAutorizacaoDTO dto, String responsavel) {
        StatusAutorizacaoImagem atual = p.statusEfetivo();
        String justificativa;
        switch (dto.decisao()) {
            case AUTORIZADA -> {
                if (!notBlank(p.getTermoArquivoId())) {
                    throw new IllegalStateException("Nenhum termo enviado para " + p.getNome() + ".");
                }
                if (dto.tipoAssinatura() == null) {
                    throw new IllegalArgumentException("Informe o tipo de assinatura conferido (gov.br, e-CPF ou e-CNPJ).");
                }
                if (dto.nivel() == null) {
                    throw new IllegalArgumentException("Informe até onde a pessoa autorizou o uso (pesquisa, editorial ou comercial).");
                }
                p.setStatus(StatusAutorizacaoImagem.AUTORIZADA);
                p.setTipoAssinatura(dto.tipoAssinatura());
                p.setAssinadoPor(notBlank(dto.assinadoPor()) ? dto.assinadoPor().trim() : p.getNome());
                p.setMotivo(null);
                p.setUsosAutorizados(List.of(dto.nivel()));
                p.setAceitaRateio(Boolean.TRUE.equals(dto.aceitaRateio()));
                justificativa = "Anuência de " + p.getNome() + " conferida (" + dto.tipoAssinatura()
                        + "), assinada por " + p.getAssinadoPor() + ". Uso autorizado até: " + dto.nivel()
                        + (Boolean.TRUE.equals(p.getAceitaRateio()) ? "; quer entrar no rateio." : ".");
            }
            case RECUSADA -> {
                if (!notBlank(dto.motivo())) {
                    throw new IllegalArgumentException("Informe o motivo da recusa.");
                }
                p.setStatus(StatusAutorizacaoImagem.RECUSADA);
                p.setUsosAutorizados(null);
                p.setAceitaRateio(null);
                p.setTipoAssinatura(null);
                p.setAssinadoPor(null);
                p.setMotivo(dto.motivo().trim());
                justificativa = "Anuência de " + p.getNome() + " recusada: " + p.getMotivo();
            }
            case REVOGADA -> {
                if (atual != StatusAutorizacaoImagem.AUTORIZADA) {
                    throw new IllegalStateException("Só uma autorização dada pode ser revogada.");
                }
                p.setStatus(StatusAutorizacaoImagem.REVOGADA);
                p.setUsosAutorizados(null);
                p.setAceitaRateio(null);
                p.setMotivo(notBlank(dto.motivo()) ? dto.motivo().trim() : "Revogada a pedido da pessoa");
                justificativa = "Anuência de " + p.getNome() + " revogada para licenças futuras: " + p.getMotivo();
            }
            default -> throw new IllegalArgumentException("Decisão inválida");
        }
        p.setDecididoPor(responsavel);
        p.setDecididoEm(Instant.now());
        return justificativa;
    }

    /* =====================================================
       UTIL
       ===================================================== */

    private static void limparDecisao(PessoaNaImagem p) {
        p.setUsosAutorizados(null);
        p.setAceitaRateio(null);
        p.setTipoAssinatura(null);
        p.setAssinadoPor(null);
        p.setDecididoPor(null);
        p.setDecididoEm(null);
        p.setMotivo(null);
    }

    private Mono<ItemAcervo> buscar(String itemId) {
        return itemRepository.findById(itemId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")));
    }

    /** Atleta só mexe em item dela (licenciável ou de memória). */
    private Mono<ItemAcervo> buscarDaTitular(String itemId, String atletaTitularId) {
        return buscar(itemId).flatMap(item -> {
            if (atletaTitularId != null
                    && (item.getAtletasIds() == null || !item.getAtletasIds().contains(atletaTitularId))) {
                return Mono.error(new IllegalArgumentException("Item não encontrado"));
            }
            return Mono.just(item);
        });
    }

    static List<PessoaNaImagem> pessoas(ItemAcervo item) {
        return item.getPessoasNaImagem() == null ? List.of() : item.getPessoasNaImagem();
    }

    static PessoaNaImagem pessoa(ItemAcervo item, String pessoaId) {
        return pessoas(item).stream().filter(p -> Objects.equals(p.getId(), pessoaId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Pessoa não encontrada neste item"));
    }

    private Mono<ItemAcervo> registrar(ItemAcervo item, String decisao, String justificativa,
                                       String responsavel, String atletaTitularId) {
        if (governancaService == null) return Mono.just(item);
        return governancaService.registrarDecisao(TipoDecisao.JURIDICA, "ITEM_ACERVO", item.getId(), decisao,
                        justificativa, responsavel, atletaTitularId != null ? "ROLE_ATLETA" : "ROLE_ADMIN")
                .thenReturn(item)
                .onErrorResume(e -> {
                    log.warn("Não foi possível registrar {} no log de governança: {}", decisao, e.getMessage());
                    return Mono.just(item);
                });
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
