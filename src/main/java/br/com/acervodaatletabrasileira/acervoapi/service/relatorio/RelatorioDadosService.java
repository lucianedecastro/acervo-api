package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import br.com.acervodaatletabrasileira.acervoapi.model.Modalidade;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.MarcoPioneiroRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ModalidadeRepository;
import br.com.acervodaatletabrasileira.acervoapi.service.AtletaService;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.text.Collator;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Reúne e conta os dados do acervo para os relatórios do Admin. */
@Service
public class RelatorioDadosService {

    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    static final String NAO_INFORMADO = "Não informado";

    private final AtletaRepository atletaRepository;
    private final ModalidadeRepository modalidadeRepository;
    private final ItemAcervoRepository itemRepository;
    private final MarcoPioneiroRepository marcoRepository;

    public RelatorioDadosService(AtletaRepository atletaRepository,
                                 ModalidadeRepository modalidadeRepository,
                                 ItemAcervoRepository itemRepository,
                                 MarcoPioneiroRepository marcoRepository) {
        this.atletaRepository = atletaRepository;
        this.modalidadeRepository = modalidadeRepository;
        this.itemRepository = itemRepository;
        this.marcoRepository = marcoRepository;
    }

    /* =====================================================
       PANORAMA (QUANTITATIVO)
       ===================================================== */

    public Mono<PanoramaAcervo> panorama() {
        return Mono.zip(
                atletaRepository.findAll().filter(AtletaService::isPublicavel).collectList(),
                modalidadeRepository.findAll().collectList(),
                itemRepository.findByStatusIn(StatusItemAcervo.statusPublicos()).collectList(),
                marcoRepository.findByStatusOrderByAnoAsc(MarcoPioneiro.Status.PUBLICADO).count()
        ).map(t -> montarPanorama(t.getT1(), t.getT2(), t.getT3(), t.getT4(), ZonedDateTime.now(FUSO)));
    }

    static PanoramaAcervo montarPanorama(List<Atleta> atletas, List<Modalidade> modalidades,
                                         List<ItemAcervo> itensPublicos, long marcosPublicados,
                                         ZonedDateTime agora) {
        Collator collator = Collator.getInstance(PT_BR);
        collator.setStrength(Collator.PRIMARY);
        Map<String, String> nomeModalidade = modalidades.stream()
                .filter(m -> m.getId() != null)
                .collect(Collectors.toMap(Modalidade::getId, m -> Objects.toString(m.getNome(), "Sem nome"), (a, b) -> a));

        long total = atletas.size();

        // Categoria
        Map<String, Long> categorias = new LinkedHashMap<>();
        categorias.put("Histórica", 0L);
        categorias.put("Ativa", 0L);
        categorias.put("Espólio", 0L);
        for (Atleta a : atletas) categorias.merge(rotuloCategoria(a.getCategoria()), 1L, Long::sum);
        List<PanoramaAcervo.Contagem> porCategoria = categorias.entrySet().stream()
                .filter(e -> e.getValue() > 0 || !NAO_INFORMADO.equals(e.getKey()))
                .map(e -> new PanoramaAcervo.Contagem(null, e.getKey(), e.getValue(), pct(e.getValue(), total)))
                .toList();

        // Estado, região, cidade
        Map<String, Long> porUf = new HashMap<>();
        Map<String, Long> porRegiaoMap = new LinkedHashMap<>();
        UnidadesFederativas.REGIOES.forEach(r -> porRegiaoMap.put(r, 0L));
        Map<String, Long> porCidadeMap = new HashMap<>();
        long semLocal = 0;
        for (Atleta a : atletas) {
            UnidadesFederativas.Uf uf = ufDe(a.getNaturalidade());
            if (uf == null) {
                semLocal++;
                continue;
            }
            porUf.merge(uf.sigla(), 1L, Long::sum);
            porRegiaoMap.merge(uf.regiao(), 1L, Long::sum);
            String cidade = a.getNaturalidade().getCidade();
            if (cidade != null && !cidade.isBlank()) {
                porCidadeMap.merge(cidade.trim() + " (" + uf.sigla() + ")", 1L, Long::sum);
            }
        }
        long comLocal = total - semLocal;

        List<PanoramaAcervo.Contagem> porRegiao = new ArrayList<>();
        porRegiaoMap.forEach((r, n) -> porRegiao.add(new PanoramaAcervo.Contagem(null, r, n, pct(n, total))));
        if (semLocal > 0) porRegiao.add(new PanoramaAcervo.Contagem(null, NAO_INFORMADO, semLocal, pct(semLocal, total)));

        List<PanoramaAcervo.Contagem> porEstado = new ArrayList<>(porUf.entrySet().stream()
                .map(e -> {
                    UnidadesFederativas.Uf uf = UnidadesFederativas.porSigla(e.getKey());
                    return new PanoramaAcervo.Contagem(uf.sigla(), uf.nome(), e.getValue(), pct(e.getValue(), total));
                })
                .sorted(maiorPrimeiro(collator))
                .toList());
        if (semLocal > 0) porEstado.add(new PanoramaAcervo.Contagem(null, NAO_INFORMADO, semLocal, pct(semLocal, total)));

        List<String> estadosSem = UnidadesFederativas.todas().stream()
                .filter(uf -> !porUf.containsKey(uf.sigla()))
                .map(UnidadesFederativas.Uf::nome)
                .sorted(collator)
                .toList();

        List<PanoramaAcervo.Contagem> porCidade = porCidadeMap.entrySet().stream()
                .map(e -> new PanoramaAcervo.Contagem(null, e.getKey(), e.getValue(), pct(e.getValue(), total)))
                .sorted(maiorPrimeiro(collator))
                .toList();

        // Modalidade (uma atleta pode ter mais de uma)
        Map<String, Long> porModalidadeMap = new HashMap<>();
        long semModalidade = 0;
        for (Atleta a : atletas) {
            Set<String> nomes = nomesModalidades(a, nomeModalidade);
            if (nomes.isEmpty()) {
                semModalidade++;
                continue;
            }
            nomes.forEach(n -> porModalidadeMap.merge(n, 1L, Long::sum));
        }
        List<PanoramaAcervo.Contagem> porModalidade = new ArrayList<>(porModalidadeMap.entrySet().stream()
                .map(e -> new PanoramaAcervo.Contagem(null, e.getKey(), e.getValue(), pct(e.getValue(), total)))
                .sorted(maiorPrimeiro(collator))
                .toList());
        if (semModalidade > 0) {
            porModalidade.add(new PanoramaAcervo.Contagem(null, NAO_INFORMADO, semModalidade, pct(semModalidade, total)));
        }

        // Itens públicos por tipo
        Map<TipoItemAcervo, Long> tipos = itensPublicos.stream()
                .filter(i -> i.getTipo() != null)
                .collect(Collectors.groupingBy(ItemAcervo::getTipo, Collectors.counting()));
        long totalItens = itensPublicos.size();
        List<PanoramaAcervo.Contagem> itensPorTipo = new ArrayList<>(tipos.entrySet().stream()
                .map(e -> new PanoramaAcervo.Contagem(e.getKey().name(), rotuloTipo(e.getKey()), e.getValue(),
                        pct(e.getValue(), totalItens)))
                .sorted(maiorPrimeiro(collator))
                .toList());
        long semTipo = itensPublicos.stream().filter(i -> i.getTipo() == null).count();
        if (semTipo > 0) itensPorTipo.add(new PanoramaAcervo.Contagem(null, NAO_INFORMADO, semTipo, pct(semTipo, totalItens)));

        // Lista de atletas
        List<PanoramaAcervo.AtletaLinha> linhas = atletas.stream()
                .map(a -> {
                    UnidadesFederativas.Uf uf = ufDe(a.getNaturalidade());
                    return new PanoramaAcervo.AtletaLinha(
                            nomeExibicao(a),
                            String.join(", ", nomesModalidades(a, nomeModalidade)),
                            uf != null ? uf.sigla() : "",
                            uf != null ? uf.nome() : "",
                            uf != null ? uf.regiao() : "",
                            uf != null && a.getNaturalidade().getCidade() != null ? a.getNaturalidade().getCidade().trim() : "",
                            rotuloCategoria(a.getCategoria()),
                            Boolean.TRUE.equals(a.getPioneira()));
                })
                .sorted(Comparator.comparing(PanoramaAcervo.AtletaLinha::nome, collator))
                .toList();

        long modalidadesNoAcervo = modalidades.stream().filter(m -> !Boolean.FALSE.equals(m.getAtiva())).count();

        return new PanoramaAcervo(
                agora,
                total,
                comLocal,
                total - semModalidade,
                porUf.size(),
                porCidadeMap.size(),
                porModalidadeMap.size(),
                modalidadesNoAcervo,
                totalItens,
                marcosPublicados,
                atletas.stream().filter(a -> Boolean.TRUE.equals(a.getPioneira())).count(),
                porCategoria,
                porRegiao,
                porEstado,
                estadosSem,
                porModalidade,
                porCidade,
                itensPorTipo,
                linhas
        );
    }

    /* =====================================================
       LINHA DO TEMPO (PIONEIRAS)
       ===================================================== */

    public Mono<LinhaDoTempo> linhaDoTempo(boolean incluirRascunhos) {
        var marcos = incluirRascunhos
                ? marcoRepository.findAllByOrderByAnoAsc()
                : marcoRepository.findByStatusOrderByAnoAsc(MarcoPioneiro.Status.PUBLICADO);
        return Mono.zip(
                marcos.collectList(),
                atletaRepository.findAll().collectMap(Atleta::getId),
                modalidadeRepository.findAll().collectList()
        ).map(t -> montarLinhaDoTempo(t.getT1(), t.getT2(), t.getT3(), incluirRascunhos, ZonedDateTime.now(FUSO)));
    }

    static LinhaDoTempo montarLinhaDoTempo(List<MarcoPioneiro> marcos, Map<String, Atleta> atletas,
                                           List<Modalidade> modalidades, boolean incluirRascunhos,
                                           ZonedDateTime agora) {
        Map<String, String> nomeModalidade = modalidades.stream()
                .filter(m -> m.getId() != null)
                .collect(Collectors.toMap(Modalidade::getId, m -> Objects.toString(m.getNome(), ""), (a, b) -> a));

        List<LinhaDoTempo.Marco> saida = marcos.stream()
                .sorted(Comparator.comparing(MarcoPioneiro::getAno, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(m -> Objects.toString(m.getTitulo(), "")))
                .map(m -> {
                    Atleta a = m.getAtletaId() != null ? atletas.get(m.getAtletaId()) : null;
                    String modalidade = m.getModalidadeId() != null ? nomeModalidade.get(m.getModalidadeId()) : null;
                    if ((modalidade == null || modalidade.isBlank()) && a != null) {
                        modalidade = String.join(", ", nomesModalidades(a, nomeModalidade));
                    }
                    return new LinhaDoTempo.Marco(
                            m.getAno(),
                            vazioParaNull(m.getDataTexto()),
                            Objects.toString(m.getTitulo(), "").trim(),
                            TextoHtml.paragrafos(m.getDescricao()),
                            a != null ? nomeExibicao(a) : null,
                            vazioParaNull(modalidade),
                            vazioParaNull(m.getFontePesquisa()),
                            vazioParaNull(m.getLinkFontePesquisa()),
                            imagemDo(m, a),
                            creditoDo(m, a),
                            m.getStatus() == MarcoPioneiro.Status.PUBLICADO);
                })
                .toList();
        return new LinhaDoTempo(agora, incluirRascunhos, saida);
    }

    /* =====================================================
       APOIO
       ===================================================== */

    static String nomeExibicao(Atleta a) {
        String social = a.getNomeSocial();
        return social != null && !social.isBlank() ? social.trim() : Objects.toString(a.getNome(), "").trim();
    }

    private static Set<String> nomesModalidades(Atleta a, Map<String, String> nomeModalidade) {
        Set<String> nomes = new LinkedHashSet<>();
        if (a.getModalidadesIds() != null) {
            for (String id : a.getModalidadesIds()) {
                String n = id != null ? nomeModalidade.get(id) : null;
                if (n != null && !n.isBlank()) nomes.add(n.trim());
            }
        }
        return nomes;
    }

    private static UnidadesFederativas.Uf ufDe(LocalAtleta local) {
        return local != null && local.preenchido() ? UnidadesFederativas.porSigla(local.getUf()) : null;
    }

    private static String imagemDo(MarcoPioneiro m, Atleta a) {
        if (m.getImagem() != null && naoVazio(m.getImagem().getUrl())) return m.getImagem().getUrl();
        if (a == null) return null;
        if (a.getFotoDestaque() != null && naoVazio(a.getFotoDestaque().getUrl())) return a.getFotoDestaque().getUrl();
        if (naoVazio(a.getFotoDestaqueUrl())) return a.getFotoDestaqueUrl();
        if (a.getFotoPerfil() != null && naoVazio(a.getFotoPerfil().getUrl())) return a.getFotoPerfil().getUrl();
        return null;
    }

    /** Crédito da mesma imagem que {@link #imagemDo} escolhe. */
    private static String creditoDo(MarcoPioneiro m, Atleta a) {
        if (m.getImagem() != null && naoVazio(m.getImagem().getUrl())) return vazioParaNull(m.getCreditoImagem());
        if (a == null) return null;
        if (a.getFotoDestaque() != null && naoVazio(a.getFotoDestaque().getUrl()))
            return vazioParaNull(a.getFotoDestaque().getCredito());
        if (naoVazio(a.getFotoDestaqueUrl())) return null;
        if (a.getFotoPerfil() != null && naoVazio(a.getFotoPerfil().getUrl()))
            return vazioParaNull(a.getFotoPerfil().getCredito());
        return null;
    }

    static String rotuloCategoria(Atleta.CategoriaAtleta c) {
        if (c == null) return NAO_INFORMADO;
        return switch (c) {
            case HISTORICA -> "Histórica";
            case ATIVA -> "Ativa";
            case ESPOLIO -> "Espólio";
        };
    }

    static String rotuloTipo(TipoItemAcervo t) {
        return switch (t) {
            case FOTO -> "Fotografias";
            case VIDEO -> "Vídeos";
            case AUDIO -> "Áudios";
            case DOCUMENTO_OFICIAL -> "Documentos oficiais";
            case CREDENCIAL -> "Credenciais";
            case RECORTE_IMPRENSA -> "Recortes de imprensa";
            case OBJETO_FISICO -> "Objetos";
        };
    }

    private static Comparator<PanoramaAcervo.Contagem> maiorPrimeiro(Collator collator) {
        return Comparator.comparingLong(PanoramaAcervo.Contagem::quantidade).reversed()
                .thenComparing(PanoramaAcervo.Contagem::rotulo, collator);
    }

    private static double pct(long parte, long total) {
        return total == 0 ? 0 : (double) parte / total;
    }

    private static boolean naoVazio(String s) {
        return s != null && !s.isBlank();
    }

    private static String vazioParaNull(String s) {
        return naoVazio(s) ? s.trim() : null;
    }
}
