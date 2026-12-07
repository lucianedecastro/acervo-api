package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AprovacaoPedidoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DownloadLicencaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PedidoLicenciamentoAdminDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PedidoLicenciamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.*;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.LicenciamentoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.TransacaoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Pedido de licenciamento feito pelo site, com análise da curadoria,
 * e a entrega do original depois do pagamento.
 *
 * FLUXO:
 * 1. Quem quer licenciar preenche o formulário do item → SOLICITADO.
 *    A curadoria recebe um aviso por e-mail.
 * 2. A curadoria aprova definindo valor (e prazo) → cobrança com split no
 *    Asaas → AGUARDANDO_PAGAMENTO; o link de pagamento vai por e-mail.
 *    Ou nega → NEGADO, com mensagem cuidadosa.
 * 3. O Asaas confirma o pagamento (webhook ou sincronização) → APROVADO,
 *    link de download do original (expira) por e-mail, aviso à curadoria
 *    e selo da licença na blockchain em segundo plano.
 */
@Service
@Slf4j
public class PedidoLicenciamentoService {

    static final String ORIGEM_SITE = "PEDIDO_SITE";
    static final Duration VALIDADE_LINK_DOWNLOAD = Duration.ofDays(30);
    static final Duration VALIDADE_URL_ARQUIVO = Duration.ofHours(1);
    static final int LIMITE_ACESSOS_DOWNLOAD = 20;
    private static final int LIMITE_PEDIDOS_POR_HORA = 30;
    private static final Set<String> TIPOS_USO = Set.of("EDITORIAL", "EDUCATIVO", "PESQUISA", "INSTITUCIONAL", "COMERCIAL");

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(FUSO);

    private final LicenciamentoRepository licenciamentos;
    private final ItemAcervoRepository itens;
    private final AtletaRepository atletas;
    private final TransacaoRepository transacoes;
    private final LicenciamentoService licenciamentoService;
    private final EmailSender email;
    private final CloudinaryService cloudinary;
    private final GovernancaService governanca;
    private final String frontendUrl;
    private final String emailCuradoria;

    private final SecureRandom random = new SecureRandom();
    private final AtomicLong janelaInicio = new AtomicLong(System.currentTimeMillis());
    private final AtomicInteger pedidosNaJanela = new AtomicInteger();

    public PedidoLicenciamentoService(
            LicenciamentoRepository licenciamentos,
            ItemAcervoRepository itens,
            AtletaRepository atletas,
            TransacaoRepository transacoes,
            LicenciamentoService licenciamentoService,
            EmailSender email,
            CloudinaryService cloudinary,
            GovernancaService governanca,
            @Value("${app.frontend-url}") String frontendUrl,
            @Value("${app.curadoria-email:}") String emailCuradoria
    ) {
        this.licenciamentos = licenciamentos;
        this.itens = itens;
        this.atletas = atletas;
        this.transacoes = transacoes;
        this.licenciamentoService = licenciamentoService;
        this.email = email;
        this.cloudinary = cloudinary;
        this.governanca = governanca;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.emailCuradoria = emailCuradoria == null ? "" : emailCuradoria.trim();
    }

    /* =====================================================
       1. PEDIDO PELO SITE
       ===================================================== */

    public Mono<Map<String, String>> criarPedido(PedidoLicenciamentoDTO dto) {
        Map<String, String> ok = Map.of("mensagem",
                "Pedido recebido! A curadoria vai analisar e responder por e-mail.");

        // Robô preencheu o campo invisível: responde igual, sem gravar nada.
        if (dto.site() != null && !dto.site().isBlank()) {
            return Mono.just(ok);
        }
        if (!dentroDoLimite()) {
            return Mono.error(new IllegalStateException("Muitos pedidos agora. Tente novamente em alguns minutos."));
        }

        String documento = somenteDigitos(dto.documento());
        if (documento.length() != 11 && documento.length() != 14) {
            return Mono.error(new IllegalArgumentException("Informe um CPF (11 dígitos) ou CNPJ (14 dígitos)"));
        }
        String tipoUso = dto.tipoUso().trim().toUpperCase(Locale.ROOT);
        if (!TIPOS_USO.contains(tipoUso)) {
            return Mono.error(new IllegalArgumentException("Tipo de uso inválido"));
        }

        return itens.findById(dto.itemAcervoId())
                .filter(ItemAcervo::visivelPublicamente)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item -> {
                    if (!item.podeSerLicenciado()) {
                        return Mono.error(new IllegalStateException("Este item não está disponível para licenciamento"));
                    }
                    if (item.getAtletasIds() == null || item.getAtletasIds().isEmpty()) {
                        return Mono.error(new IllegalStateException("Este item não tem atleta titular cadastrada"));
                    }
                    // Uso comercial sem autorização de todas as pessoas da imagem: já avisa aqui.
                    AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, tipoUso);

                    Instant agora = Instant.now();
                    Licenciamento pedido = new Licenciamento();
                    pedido.setItemAcervoId(item.getId());
                    pedido.setAtletaId(item.getAtletasIds().get(0));
                    pedido.setNomeLicenciado(dto.nome().trim());
                    pedido.setDocumentoIdentificadorLicenciado(documento);
                    pedido.setEmailLicenciado(dto.email().trim().toLowerCase(Locale.ROOT));
                    pedido.setTelefoneLicenciado(vazioParaNulo(dto.telefone()));
                    pedido.setTipoUso(tipoUso);
                    pedido.setDescricaoUso(dto.descricaoUso().trim());
                    pedido.setOrigem(ORIGEM_SITE);
                    pedido.setStatus(StatusLicenciamento.SOLICITADO);
                    pedido.setCriadoEm(agora);
                    pedido.setAtualizadoEm(agora);

                    return licenciamentos.save(pedido)
                            .flatMap(salvo -> avisos(
                                    enviar(salvo.getEmailLicenciado(), "Recebemos seu pedido de licenciamento",
                                            htmlPedidoRecebido(salvo, item), textoPedidoRecebido(salvo, item)),
                                    enviar(emailCuradoria, "Novo pedido de licenciamento: " + item.getTitulo(),
                                            htmlAvisoCuradoria("Novo pedido de licenciamento", salvo, item,
                                                    "Analise em Admin > Licenciamentos > Pedidos."),
                                            "Novo pedido de licenciamento de " + salvo.getNomeLicenciado()
                                                    + " para \"" + item.getTitulo() + "\". Analise em "
                                                    + frontendUrl + "/admin/licenciamentos/pedidos")
                            ).thenReturn(ok));
                });
    }

    /* =====================================================
       2. CURADORIA
       ===================================================== */

    public Flux<PedidoLicenciamentoAdminDTO> listarAdmin() {
        return licenciamentos.findAll()
                .sort(Comparator.comparing(
                        (Licenciamento l) -> l.getCriadoEm() == null ? Instant.EPOCH : l.getCriadoEm()).reversed())
                .concatMap(this::paraAdmin);
    }

    public Mono<PedidoLicenciamentoAdminDTO> aprovar(String id, AprovacaoPedidoDTO dto, String responsavel) {
        return buscar(id)
                .flatMap(pedido -> {
                    if (pedido.getStatus() != StatusLicenciamento.SOLICITADO || pedido.getTransacaoId() != null) {
                        return Mono.error(new IllegalStateException("Só é possível aprovar pedidos ainda não analisados"));
                    }
                    pedido.setValorLicenciamento(dto.valor());
                    pedido.setPrazoMeses(dto.prazoMeses());

                    return licenciamentoService.gerarCobrancaDoPedido(pedido, dto.valor())
                            .flatMap(transacao -> {
                                if (StatusFinanceiro.ERRO_GATEWAY.equals(transacao.getStatusFinanceiro())
                                        || transacao.getLinkPagamento() == null) {
                                    return Mono.error(new IllegalStateException("O Asaas não criou a cobrança: "
                                            + Objects.toString(transacao.getErroGateway(), "erro desconhecido")));
                                }
                                pedido.setTransacaoId(transacao.getId());
                                pedido.setStatus(StatusLicenciamento.AGUARDANDO_PAGAMENTO);
                                pedido.setAprovadoPor(responsavel);
                                pedido.setAtualizadoEm(Instant.now());

                                return licenciamentos.save(pedido)
                                        .flatMap(salvo -> itens.findById(salvo.getItemAcervoId())
                                                .flatMap(item -> enviar(salvo.getEmailLicenciado(),
                                                        "Seu pedido foi aprovado: link de pagamento",
                                                        htmlAprovado(salvo, item, transacao.getLinkPagamento()),
                                                        textoAprovado(salvo, item, transacao.getLinkPagamento())))
                                                .then(registrar(salvo, "PEDIDO_APROVADO",
                                                        "Pedido aprovado por " + moeda(dto.valor()) + "; cobrança "
                                                                + transacao.getGatewayId(), responsavel))
                                                .then(paraAdmin(salvo)));
                            });
                });
    }

    public Mono<PedidoLicenciamentoAdminDTO> negar(String id, String motivo, String responsavel) {
        return buscar(id)
                .flatMap(pedido -> {
                    if (pedido.getStatus() != StatusLicenciamento.SOLICITADO) {
                        return Mono.error(new IllegalStateException(
                                "Só é possível negar pedidos ainda não aprovados (uma cobrança enviada se cancela no Asaas)"));
                    }
                    pedido.setStatus(StatusLicenciamento.NEGADO);
                    pedido.setMotivoNegativa(vazioParaNulo(motivo));
                    pedido.setAtualizadoEm(Instant.now());
                    return licenciamentos.save(pedido)
                            .flatMap(salvo -> itens.findById(salvo.getItemAcervoId())
                                    .flatMap(item -> enviar(salvo.getEmailLicenciado(),
                                            "Sobre seu pedido de licenciamento",
                                            htmlNegado(salvo, item), textoNegado(salvo, item)))
                                    .then(registrar(salvo, "PEDIDO_NEGADO",
                                            Objects.toString(salvo.getMotivoNegativa(), "Sem motivo informado"), responsavel))
                                    .then(paraAdmin(salvo)));
                });
    }

    /** Novo link de download (o anterior deixa de valer). */
    public Mono<PedidoLicenciamentoAdminDTO> reenviarDownload(String id) {
        return buscar(id)
                .flatMap(lic -> lic.getStatus() != StatusLicenciamento.APROVADO
                        ? Mono.error(new IllegalStateException("O link de download só existe depois do pagamento confirmado"))
                        : emitirLinkDownload(lic).then(buscar(id)).flatMap(this::paraAdmin));
    }

    /* =====================================================
       3. PAGAMENTO CONFIRMADO
       ===================================================== */

    /**
     * Chamado quando a transação fica liquidada (webhook do Asaas ou
     * sincronização manual). Idempotente: se a licença já foi aprovada
     * e o link enviado, não faz nada.
     */
    public Mono<Void> aoConfirmarPagamento(Transacao transacao) {
        return licenciamentos.findFirstByTransacaoId(transacao.getId())
                .filter(lic -> !(lic.getStatus() == StatusLicenciamento.APROVADO && lic.getTokenDownloadHash() != null))
                .flatMap(lic -> {
                    Instant agora = Instant.now();
                    lic.setStatus(StatusLicenciamento.APROVADO);
                    lic.setPagamentoConfirmadoEm(agora);
                    if (lic.getPrazoMeses() != null) {
                        lic.setValidoAte(agora.atZone(FUSO).plusMonths(lic.getPrazoMeses()).toInstant());
                    }
                    if (lic.getAprovadoPor() == null) lic.setAprovadoPor("pagamento-confirmado");
                    lic.setAtualizadoEm(agora);

                    return licenciamentos.save(lic)
                            .flatMap(this::emitirLinkDownload)
                            .flatMap(salvo -> itens.findById(salvo.getItemAcervoId())
                                    .flatMap(item -> enviar(emailCuradoria, "Licença paga: " + item.getTitulo(),
                                            htmlAvisoCuradoria("Pagamento confirmado", salvo, item,
                                                    "O link de download do original já foi enviado a quem licenciou."
                                                            + " O repasse da atleta segue pelo split do Asaas."),
                                            "Pagamento confirmado da licença de \"" + item.getTitulo() + "\" para "
                                                    + salvo.getNomeLicenciado() + "."))
                                    .thenReturn(salvo))
                            .doOnNext(this::selarEmSegundoPlano)
                            .then();
                });
    }

    /* =====================================================
       4. DOWNLOAD (LINK DO E-MAIL)
       ===================================================== */

    public Mono<DownloadLicencaDTO> obterDownload(String token) {
        if (token == null || token.isBlank()) {
            return Mono.error(new IllegalArgumentException("Link de download inválido"));
        }
        return licenciamentos.findByTokenDownloadHash(hash(token))
                .switchIfEmpty(Mono.error(new IllegalArgumentException(
                        "Link de download inválido. Se você recebeu um link mais novo, use o último e-mail.")))
                .flatMap(lic -> {
                    if (lic.getStatus() != StatusLicenciamento.APROVADO) {
                        return Mono.error(new IllegalStateException("Esta licença não está ativa"));
                    }
                    int acessos = lic.getDownloadsRealizados() == null ? 0 : lic.getDownloadsRealizados();
                    boolean expirou = lic.getDownloadExpiraEm() == null || lic.getDownloadExpiraEm().isBefore(Instant.now());
                    if (expirou || acessos >= LIMITE_ACESSOS_DOWNLOAD) {
                        return Mono.error(new IllegalStateException(
                                "Este link de download expirou. Escreva para a curadoria e enviamos um novo."));
                    }
                    return itens.findById(lic.getItemAcervoId())
                            .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                            .flatMap(item -> {
                                List<DownloadLicencaDTO.Arquivo> arquivos = new ArrayList<>();
                                List<FotoAcervo> fotos = item.getFotos() == null ? List.of() : item.getFotos();
                                for (int i = 0; i < fotos.size(); i++) {
                                    FotoAcervo f = fotos.get(i);
                                    if (f.getPublicId() == null) continue;
                                    String nome = f.getNomeArquivo() != null && !f.getNomeArquivo().isBlank()
                                            ? f.getNomeArquivo()
                                            : "original-" + (i + 1) + "." + CloudinaryService.extensao(null);
                                    arquivos.add(new DownloadLicencaDTO.Arquivo(nome,
                                            cloudinary.gerarLinkDownloadOriginal(f.getPublicId(), f.getNomeArquivo(),
                                                    VALIDADE_URL_ARQUIVO)));
                                }
                                lic.setDownloadsRealizados(acessos + 1);
                                return licenciamentos.save(lic).thenReturn(new DownloadLicencaDTO(
                                        item.getTitulo(),
                                        lic.getNomeLicenciado(),
                                        lic.getTipoUso(),
                                        lic.getValidoAte(),
                                        lic.getDownloadExpiraEm(),
                                        lic.getBlockchainTxId(),
                                        arquivos));
                            });
                });
    }

    /* =====================================================
       APOIO
       ===================================================== */

    /** Gera um token novo, guarda só o hash e envia o link a quem licenciou. */
    private Mono<Licenciamento> emitirLinkDownload(Licenciamento lic) {
        String token = novoToken();
        Instant agora = Instant.now();
        lic.setTokenDownloadHash(hash(token));
        lic.setDownloadExpiraEm(agora.plus(VALIDADE_LINK_DOWNLOAD));
        lic.setDownloadsRealizados(0);
        lic.setLinkDownloadEnviadoEm(agora);
        lic.setAtualizadoEm(agora);
        return licenciamentos.save(lic)
                .flatMap(salvo -> itens.findById(salvo.getItemAcervoId())
                        .flatMap(item -> enviar(salvo.getEmailLicenciado(),
                                "Pagamento confirmado: baixe o original licenciado",
                                htmlDownload(salvo, item, linkDownload(token)),
                                textoDownload(salvo, item, linkDownload(token))))
                        .thenReturn(salvo));
    }

    /** O selo espera a confirmação da rede (pode levar ~1 min): não segura o webhook. */
    private void selarEmSegundoPlano(Licenciamento lic) {
        if (lic.getBlockchainTxId() != null) return;
        licenciamentoService.registrarSeloInstitucional(lic.getId(), "pagamento-confirmado")
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe(
                        ok -> log.info("Licença {} selada na blockchain: {}", ok.getId(), ok.getBlockchainTxId()),
                        erro -> log.warn("Selo da licença {} não registrado agora: {}", lic.getId(), erro.getMessage()));
    }

    private Mono<Licenciamento> buscar(String id) {
        return licenciamentos.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Pedido não encontrado")));
    }

    private Mono<PedidoLicenciamentoAdminDTO> paraAdmin(Licenciamento l) {
        Mono<Optional<ItemAcervo>> item = l.getItemAcervoId() == null ? Mono.just(Optional.empty())
                : itens.findById(l.getItemAcervoId()).map(Optional::of).defaultIfEmpty(Optional.empty());
        Mono<Optional<Atleta>> atleta = l.getAtletaId() == null ? Mono.just(Optional.empty())
                : atletas.findById(l.getAtletaId()).map(Optional::of).defaultIfEmpty(Optional.empty());
        Mono<Optional<Transacao>> transacao = l.getTransacaoId() == null ? Mono.just(Optional.empty())
                : transacoes.findById(l.getTransacaoId()).map(Optional::of).defaultIfEmpty(Optional.empty());

        return Mono.zip(item, atleta, transacao).map(t -> {
            ItemAcervo i = t.getT1().orElse(null);
            Atleta a = t.getT2().orElse(null);
            Transacao tr = t.getT3().orElse(null);
            String nomeAtleta = a == null ? null
                    : (a.getNomeSocial() != null && !a.getNomeSocial().isBlank() ? a.getNomeSocial() : a.getNome());
            return new PedidoLicenciamentoAdminDTO(
                    l.getId(),
                    l.getStatus() == null ? null : l.getStatus().name(),
                    l.getOrigem() == null ? "CURADORIA" : l.getOrigem(),
                    l.getItemAcervoId(),
                    i == null ? null : i.getTitulo(),
                    l.getAtletaId(),
                    nomeAtleta,
                    l.getNomeLicenciado(),
                    l.getDocumentoIdentificadorLicenciado(),
                    l.getEmailLicenciado(),
                    l.getTelefoneLicenciado(),
                    l.getTipoUso(),
                    l.getDescricaoUso(),
                    l.getValorLicenciamento(),
                    l.getPrazoMeses(),
                    l.getMotivoNegativa(),
                    l.getTransacaoId(),
                    tr == null ? null : tr.getStatusFinanceiro(),
                    tr == null ? null : tr.getLinkPagamento(),
                    tr == null ? null : tr.getErroGateway(),
                    l.getPagamentoConfirmadoEm(),
                    l.getLinkDownloadEnviadoEm(),
                    l.getDownloadExpiraEm(),
                    l.getDownloadsRealizados(),
                    l.getBlockchainTxId(),
                    l.getCriadoEm());
        });
    }

    private Mono<Void> registrar(Licenciamento l, String decisao, String justificativa, String responsavel) {
        if (governanca == null) return Mono.empty();
        return governanca.registrarDecisao(TipoDecisao.LICENCIAMENTO, "LICENCIAMENTO", l.getId(),
                        decisao, justificativa, responsavel, "ROLE_ADMIN")
                .then()
                .onErrorResume(e -> {
                    log.warn("Log de governança não registrado para {}: {}", l.getId(), e.getMessage());
                    return Mono.empty();
                });
    }

    /** E-mail é aviso: uma falha no envio não desfaz o pedido nem a aprovação. */
    private Mono<Void> enviar(String para, String assunto, String html, String texto) {
        if (para == null || para.isBlank()) return Mono.empty();
        return email.enviar(para, assunto, html, texto)
                .onErrorResume(e -> {
                    log.warn("E-mail '{}' não enviado: {}", assunto, e.getMessage());
                    return Mono.empty();
                });
    }

    private static Mono<Void> avisos(Mono<Void> a, Mono<Void> b) {
        return a.then(b);
    }

    private boolean dentroDoLimite() {
        long agora = System.currentTimeMillis();
        long inicio = janelaInicio.get();
        if (agora - inicio > Duration.ofHours(1).toMillis() && janelaInicio.compareAndSet(inicio, agora)) {
            pedidosNaJanela.set(0);
        }
        return pedidosNaJanela.incrementAndGet() <= LIMITE_PEDIDOS_POR_HORA;
    }

    private String linkDownload(String token) {
        return frontendUrl + "/licenca/" + token;
    }

    private String novoToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String somenteDigitos(String v) {
        return v == null ? "" : v.replaceAll("\\D", "");
    }

    private static String vazioParaNulo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(new Locale("pt", "BR")).format(valor == null ? BigDecimal.ZERO : valor);
    }

    /** Texto vindo do formulário entra no HTML do e-mail sempre escapado. */
    static String esc(String v) {
        if (v == null) return "";
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String rotuloUso(String tipoUso) {
        if (tipoUso == null) return "";
        return switch (tipoUso) {
            case "EDITORIAL" -> "editorial";
            case "EDUCATIVO" -> "educativo";
            case "PESQUISA" -> "pesquisa";
            case "INSTITUCIONAL" -> "institucional";
            case "COMERCIAL" -> "comercial";
            default -> tipoUso.toLowerCase(Locale.ROOT);
        };
    }

    /* =====================================================
       E-MAILS
       ===================================================== */

    private static final String CAIXA = "<div style=\"font-family:Arial,sans-serif;max-width:520px;margin:0 auto;color:#2A211A\">";
    private static final String BOTAO = "display:inline-block;background:#C9A45C;color:#2A211A;padding:12px 24px;text-decoration:none;border-radius:2px";
    private static final String NOTA = "font-size:13px;color:#5C5142";
    private static final String ASSINATURA = "<p style=\"" + NOTA + "\">Acervo Carmen Brandão da Mulher Brasileira no Esporte</p></div>";

    private String linkItem(ItemAcervo item) {
        return frontendUrl + "/acervo/item/" + item.getId();
    }

    private String htmlPedidoRecebido(Licenciamento l, ItemAcervo item) {
        return CAIXA + "<h2 style=\"font-family:Georgia,serif\">Recebemos seu pedido</h2>"
                + "<p>Olá, " + esc(l.getNomeLicenciado()) + "!</p>"
                + "<p>Seu pedido de licenciamento de uso <strong>" + esc(rotuloUso(l.getTipoUso())) + "</strong> da imagem "
                + "<a href=\"" + linkItem(item) + "\">" + esc(item.getTitulo()) + "</a> chegou à curadoria do Acervo.</p>"
                + "<p>Vamos conferir o uso descrito e os direitos da imagem. Se estiver tudo certo, você recebe aqui o valor "
                + "e o link de pagamento. Depois do pagamento, o arquivo original chega por e-mail.</p>"
                + "<p style=\"" + NOTA + "\">Parte de cada licença vai diretamente para a atleta titular da imagem.</p>"
                + ASSINATURA;
    }

    private String textoPedidoRecebido(Licenciamento l, ItemAcervo item) {
        return "Olá, " + l.getNomeLicenciado() + "!\n\nSeu pedido de licenciamento de \"" + item.getTitulo()
                + "\" chegou à curadoria do Acervo Carmen Brandão. Se estiver tudo certo, você recebe por e-mail o valor e o "
                + "link de pagamento. Depois do pagamento, o arquivo original chega por e-mail.\n\n" + linkItem(item);
    }

    private String htmlAprovado(Licenciamento l, ItemAcervo item, String linkPagamento) {
        String prazo = l.getPrazoMeses() == null ? "uso pontual" : "uso por " + l.getPrazoMeses() + " meses";
        return CAIXA + "<h2 style=\"font-family:Georgia,serif\">Pedido aprovado</h2>"
                + "<p>Olá, " + esc(l.getNomeLicenciado()) + "!</p>"
                + "<p>A curadoria aprovou o licenciamento de uso <strong>" + esc(rotuloUso(l.getTipoUso()))
                + "</strong> (" + prazo + ") da imagem <strong>" + esc(item.getTitulo()) + "</strong>.</p>"
                + "<p>Valor: <strong>" + moeda(l.getValorLicenciamento()) + "</strong>. Você pode pagar com Pix, boleto ou cartão.</p>"
                + "<p><a href=\"" + esc(linkPagamento) + "\" style=\"" + BOTAO + "\">Pagar a licença</a></p>"
                + "<p style=\"" + NOTA + "\">Assim que o pagamento for confirmado, enviamos o link para baixar o arquivo original, "
                + "sem marca d'água. Se o botão não funcionar, copie este endereço:<br>" + esc(linkPagamento) + "</p>"
                + ASSINATURA;
    }

    private String textoAprovado(Licenciamento l, ItemAcervo item, String linkPagamento) {
        return "Olá, " + l.getNomeLicenciado() + "!\n\nA curadoria aprovou o licenciamento de \"" + item.getTitulo()
                + "\". Valor: " + moeda(l.getValorLicenciamento()) + ".\n\nPague por este link (Pix, boleto ou cartão):\n"
                + linkPagamento + "\n\nAssim que o pagamento for confirmado, enviamos o link para baixar o original.";
    }

    private String htmlNegado(Licenciamento l, ItemAcervo item) {
        String motivo = l.getMotivoNegativa() == null ? ""
                : "<p style=\"background:#F6F1E7;padding:12px 16px;border-left:3px solid #8C4A3D\">" + esc(l.getMotivoNegativa()) + "</p>";
        return CAIXA + "<h2 style=\"font-family:Georgia,serif\">Sobre seu pedido</h2>"
                + "<p>Olá, " + esc(l.getNomeLicenciado()) + "!</p>"
                + "<p>Agradecemos o interesse na imagem <strong>" + esc(item.getTitulo()) + "</strong>. Desta vez, "
                + "não foi possível aprovar o licenciamento para o uso descrito.</p>" + motivo
                + "<p>A imagem continua disponível para consulta no Acervo, e você pode responder a este e-mail se quiser "
                + "conversar sobre outro tipo de uso.</p>" + ASSINATURA;
    }

    private String textoNegado(Licenciamento l, ItemAcervo item) {
        return "Olá, " + l.getNomeLicenciado() + "!\n\nAgradecemos o interesse em \"" + item.getTitulo()
                + "\". Desta vez, não foi possível aprovar o licenciamento para o uso descrito."
                + (l.getMotivoNegativa() == null ? "" : "\n\n" + l.getMotivoNegativa())
                + "\n\nA imagem continua disponível para consulta no Acervo.";
    }

    private String htmlDownload(Licenciamento l, ItemAcervo item, String link) {
        String validade = l.getValidoAte() == null ? "" : "<li>Licença válida até " + DATA.format(l.getValidoAte()) + "</li>";
        return CAIXA + "<h2 style=\"font-family:Georgia,serif\">Pagamento confirmado</h2>"
                + "<p>Olá, " + esc(l.getNomeLicenciado()) + "!</p>"
                + "<p>Recebemos o pagamento da licença da imagem <strong>" + esc(item.getTitulo()) + "</strong>. "
                + "O arquivo original, sem marca d'água, está pronto para download.</p>"
                + "<p><a href=\"" + link + "\" style=\"" + BOTAO + "\">Baixar o original</a></p>"
                + "<ul style=\"" + NOTA + "\"><li>Uso licenciado: " + esc(rotuloUso(l.getTipoUso())) + "</li>" + validade
                + "<li>O link vale até " + DATA.format(l.getDownloadExpiraEm()) + "</li>"
                + "<li>A licença recebe um selo de integridade em blockchain, que comprova a autenticidade do registro</li></ul>"
                + "<p style=\"" + NOTA + "\">Ao publicar, credite: Acervo Carmen Brandão / " + esc(item.getTitulo()) + ". "
                + "Parte deste valor foi repassada diretamente à atleta titular. Obrigado por apoiar a memória das mulheres no esporte.</p>"
                + "<p style=\"" + NOTA + "\">Se o botão não funcionar, copie este endereço:<br>" + link + "</p>"
                + ASSINATURA;
    }

    private String textoDownload(Licenciamento l, ItemAcervo item, String link) {
        return "Olá, " + l.getNomeLicenciado() + "!\n\nRecebemos o pagamento da licença de \"" + item.getTitulo()
                + "\". Baixe o arquivo original por este link (válido até " + DATA.format(l.getDownloadExpiraEm()) + "):\n"
                + link + "\n\nAo publicar, credite: Acervo Carmen Brandão.";
    }

    private String htmlAvisoCuradoria(String titulo, Licenciamento l, ItemAcervo item, String rodape) {
        return CAIXA + "<h2 style=\"font-family:Georgia,serif\">" + esc(titulo) + "</h2>"
                + "<p><strong>Item:</strong> <a href=\"" + linkItem(item) + "\">" + esc(item.getTitulo()) + "</a></p>"
                + "<p><strong>Quem pede:</strong> " + esc(l.getNomeLicenciado()) + " (" + esc(l.getEmailLicenciado()) + ")</p>"
                + "<p><strong>Uso:</strong> " + esc(rotuloUso(l.getTipoUso())) + "</p>"
                + (l.getDescricaoUso() == null ? "" : "<p><strong>Descrição:</strong> " + esc(l.getDescricaoUso()) + "</p>")
                + (l.getValorLicenciamento() == null ? "" : "<p><strong>Valor:</strong> " + moeda(l.getValorLicenciamento()) + "</p>")
                + "<p><a href=\"" + frontendUrl + "/admin/licenciamentos/pedidos\" style=\"" + BOTAO + "\">Abrir os pedidos</a></p>"
                + "<p style=\"" + NOTA + "\">" + esc(rodape) + "</p></div>";
    }
}
