package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Gera os PDFs do Admin: panorama quantitativo e linha do tempo das Pioneiras. */
@Service
public class RelatorioPdfService {

    private static final Logger log = LoggerFactory.getLogger(RelatorioPdfService.class);
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATA_EXTENSO =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy', às' HH'h'mm", PT_BR);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /* =====================================================
       PANORAMA
       ===================================================== */

    public byte[] panorama(PanoramaAcervo p) {
        try (PdfEscrita pdf = new PdfEscrita("Panorama do Acervo Carmen Lydia", "Panorama do acervo")) {
            pdf.novaPagina();
            float x = PdfEscrita.MARGEM_X;
            float w = pdf.largura();

            // Cabeçalho
            pdf.y = PdfEscrita.A4.getHeight() - 70;
            pdf.monograma(x, pdf.y - 22, 30);
            pdf.textoEspacado("RELATÓRIO", pdf.sansForte, 8, PdfEscrita.OURO_TEXTO, x + 52, pdf.y - 8, 1.6f);
            pdf.texto("Acervo Carmen Lydia da Mulher Brasileira no Esporte", pdf.sans, 9, PdfEscrita.APAGADO, x + 52, pdf.y - 21);
            pdf.y -= 72;
            pdf.texto("Panorama do acervo", pdf.serif, 32, PdfEscrita.TINTA, x, pdf.y);
            pdf.y -= 22;
            pdf.texto("Quem são as atletas do acervo, de onde vêm e em quais modalidades atuaram.",
                    pdf.sans, 10.5f, PdfEscrita.TINTA_SUAVE, x, pdf.y);
            pdf.y -= 16;
            pdf.texto("Gerado em " + dataExtenso(p.geradoEm()), pdf.sans, 8.5f, PdfEscrita.APAGADO, x, pdf.y);
            pdf.y -= 26;

            // Números principais
            List<String[]> kpis = List.of(
                    new String[]{num(p.totalAtletas()), "atletas no acervo"},
                    new String[]{num(p.estadosRepresentados()) + " de 27", "estados representados"},
                    new String[]{num(p.cidadesRepresentadas()), "cidades natais"},
                    new String[]{num(p.modalidadesRepresentadas()), "modalidades com atletas"},
                    new String[]{num(p.itensPublicos()), "itens públicos no acervo"},
                    new String[]{num(p.marcosPublicados()), "marcos na linha do tempo"}
            );
            float gap = 12;
            float cw = (w - 2 * gap) / 3;
            float ch = 66;
            for (int i = 0; i < kpis.size(); i++) {
                int col = i % 3;
                int lin = i / 3;
                float cx = x + col * (cw + gap);
                float cy = pdf.y - lin * (ch + gap) - ch;
                pdf.retangulo(cx, cy, cw, ch, PdfEscrita.CREME);
                pdf.retangulo(cx, cy + ch - 2, cw, 2, PdfEscrita.OURO);
                pdf.texto(kpis.get(i)[0], pdf.serif, 24, PdfEscrita.TINTA, cx + 14, cy + 30);
                pdf.texto(kpis.get(i)[1], pdf.sansMedio, 8.5f, PdfEscrita.APAGADO, cx + 14, cy + 14);
            }
            pdf.y -= 2 * ch + gap + 34;

            secao(pdf, "Atletas por região", "Pela cidade natal informada no cadastro.");
            barras(pdf, p.porRegiao(), false, 0);

            secao(pdf, "Atletas por categoria", null);
            barras(pdf, p.porCategoria(), false, 0);

            secao(pdf, "Atletas por estado", "Estados com atletas cadastradas, do maior para o menor número.");
            barras(pdf, p.porEstado(), true, 0);
            if (!p.estadosSemAtletas().isEmpty()) {
                pdf.y -= 6;
                nota(pdf, "Ainda sem atletas cadastradas: " + String.join(", ", p.estadosSemAtletas()) + ".");
            }

            secao(pdf, "Atletas por modalidade",
                    "Uma atleta pode ter mais de uma modalidade, então a soma pode passar do total.");
            barras(pdf, p.porModalidade(), false, 0);

            if (!p.porCidade().isEmpty()) {
                secao(pdf, "Cidades natais com mais atletas", "As dez primeiras; a lista completa está na planilha.");
                barras(pdf, p.porCidade(), false, 10);
            }

            if (!p.itensPorTipo().isEmpty()) {
                secao(pdf, "Itens públicos do acervo por tipo", null);
                barras(pdf, p.itensPorTipo(), false, 0);
            }

            // Como ler
            pdf.garantir(96);
            pdf.y -= 16;
            pdf.retangulo(x, pdf.y, w, 0.6f, PdfEscrita.LINHA);
            pdf.y -= 18;
            pdf.textoEspacado("COMO LER ESTE RELATÓRIO", pdf.sansForte, 7.5f, PdfEscrita.OURO_TEXTO, x, pdf.y, 1.4f);
            pdf.y -= 6;
            List<String> notas = List.of(
                    "Contamos as atletas com perfil público no acervo; cadastros aguardando aprovação ou recusados ficam de fora.",
                    "Estado, região e cidade vêm da cidade natal informada no cadastro. " + num(p.atletasComCidadeNatal())
                            + " de " + num(p.totalAtletas()) + " atletas têm a cidade natal preenchida.",
                    "Os percentuais são calculados sobre o total de atletas (ou de itens, na tabela de itens).",
                    "Os dados mudam à medida que a curadoria cadastra novas atletas. Este retrato vale para a data em que foi gerado."
            );
            for (String n : notas) {
                pdf.paragrafo("•  " + n, pdf.sans, 8.5f, PdfEscrita.TINTA_SUAVE, x, w, 13);
            }

            return pdf.finalizar();
        }
    }

    private void secao(PdfEscrita pdf, String titulo, String subtitulo) {
        pdf.garantir(subtitulo != null ? 90 : 76);
        pdf.y -= 22;
        pdf.texto(titulo, pdf.serifForte, 15, PdfEscrita.TINTA, PdfEscrita.MARGEM_X, pdf.y);
        if (subtitulo != null) {
            pdf.y -= 14;
            pdf.texto(subtitulo, pdf.sans, 8.5f, PdfEscrita.APAGADO, PdfEscrita.MARGEM_X, pdf.y);
        }
        pdf.y -= 12;
    }

    private void nota(PdfEscrita pdf, String texto) {
        pdf.paragrafo(texto, pdf.serifItalico, 9, PdfEscrita.TINTA_SUAVE, PdfEscrita.MARGEM_X, pdf.largura(), 13);
    }

    /** Tabela de barras horizontais: rótulo, barra proporcional, quantidade e percentual. */
    private void barras(PdfEscrita pdf, List<PanoramaAcervo.Contagem> linhas, boolean comSigla, int limite) {
        List<PanoramaAcervo.Contagem> itens = limite > 0 && linhas.size() > limite ? linhas.subList(0, limite) : linhas;
        if (itens.isEmpty()) {
            pdf.y -= 4;
            nota(pdf, "Ainda não há dados para esta tabela.");
            return;
        }
        float x = PdfEscrita.MARGEM_X;
        float w = pdf.largura();
        float rotuloW = 150;
        float numW = 78;
        float barraX = x + rotuloW + 8;
        float barraW = w - rotuloW - 8 - numW;
        long max = itens.stream().mapToLong(PanoramaAcervo.Contagem::quantidade).max().orElse(1);
        float alt = 19;
        for (PanoramaAcervo.Contagem c : itens) {
            pdf.garantir(alt);
            pdf.y -= alt;
            float base = pdf.y + 6;
            boolean semInfo = RelatorioDadosService.NAO_INFORMADO.equals(c.rotulo());
            String rotulo = comSigla && c.codigo() != null ? c.rotulo() + " (" + c.codigo() + ")" : c.rotulo();
            List<String> r = pdf.quebrar(rotulo, pdf.sans, 9, rotuloW);
            String rot = r.isEmpty() ? "" : r.get(0) + (r.size() > 1 ? "…" : "");
            pdf.texto(rot, semInfo ? pdf.serifItalico : pdf.sans, 9, semInfo ? PdfEscrita.APAGADO : PdfEscrita.TINTA, x, base);
            pdf.retangulo(barraX, base - 1, barraW, 8, PdfEscrita.FAIXA);
            float bw = max == 0 ? 0 : barraW * c.quantidade() / max;
            if (c.quantidade() > 0) {
                pdf.retangulo(barraX, base - 1, Math.max(bw, 1.5f), 8, semInfo ? PdfEscrita.LINHA : PdfEscrita.OURO);
            }
            float xr = x + w;
            pdf.textoDireita(pct(c.percentual()), pdf.sans, 8.5f, PdfEscrita.APAGADO, xr, base);
            pdf.textoDireita(num(c.quantidade()), pdf.sansForte, 9, PdfEscrita.TINTA, xr - 40, base);
        }
        if (limite > 0 && linhas.size() > limite) {
            pdf.y -= 4;
        }
    }

    /* =====================================================
       LINHA DO TEMPO
       ===================================================== */

    public byte[] linhaDoTempo(LinhaDoTempo l) {
        return linhaDoTempo(l, baixarImagens(l.marcos()));
    }

    /** Com as fotos já baixadas (url → bytes). */
    byte[] linhaDoTempo(LinhaDoTempo l, Map<String, byte[]> fotos) {
        try (PdfEscrita pdf = new PdfEscrita("A mulher brasileira no esporte ao longo do tempo",
                "A mulher brasileira no esporte ao longo do tempo")) {
            capa(pdf, l);
            pdf.novaPagina();
            Integer decadaAtual = null;
            boolean primeiraDecada = true;
            Map<String, PDImageXObject> imagens = new HashMap<>();
            for (LinhaDoTempo.Marco m : l.marcos()) {
                Integer dec = m.decada();
                if (primeiraDecada || !Objects.equals(dec, decadaAtual)) {
                    decada(pdf, dec, primeiraDecada);
                    decadaAtual = dec;
                    primeiraDecada = false;
                }
                marco(pdf, m, imagemPdf(pdf, m.imagemUrl(), fotos, imagens));
            }
            if (l.marcos().isEmpty()) {
                pdf.y -= 20;
                pdf.paragrafo("Ainda não há marcos publicados na linha do tempo. Cadastre e publique os marcos em Admin > Pioneiras.",
                        pdf.serifItalico, 11, PdfEscrita.TINTA_SUAVE, PdfEscrita.MARGEM_X, pdf.largura(), 16);
            }
            fechamento(pdf, l);
            return pdf.finalizar();
        }
    }

    private void capa(PdfEscrita pdf, LinhaDoTempo l) {
        pdf.novaPagina(PdfEscrita.CREME, false);
        float x = PdfEscrita.MARGEM_X + 8;
        float w = pdf.largura() - 16;
        float h = PdfEscrita.A4.getHeight();

        // Moldura fina dourada
        float m = 28;
        pdf.retangulo(m, m, PdfEscrita.A4.getWidth() - 2 * m, 0.8f, PdfEscrita.OURO);
        pdf.retangulo(m, h - m, PdfEscrita.A4.getWidth() - 2 * m, 0.8f, PdfEscrita.OURO);
        pdf.retangulo(m, m, 0.8f, h - 2 * m, PdfEscrita.OURO);
        pdf.retangulo(PdfEscrita.A4.getWidth() - m, m, 0.8f, h - 2 * m + 0.8f, PdfEscrita.OURO);

        pdf.monograma(x, h - 130, 46);
        pdf.textoEspacado("ACERVO CARMEN LYDIA", pdf.sansForte, 9, PdfEscrita.OURO_TEXTO, x, h - 172, 2.2f);
        pdf.texto("da Mulher Brasileira no Esporte", pdf.sans, 9.5f, PdfEscrita.APAGADO, x, h - 186);

        pdf.y = h - 300;
        for (String linha : pdf.quebrar("A mulher brasileira no esporte ao longo do tempo", pdf.serif, 40, w - 30)) {
            pdf.texto(linha, pdf.serif, 40, PdfEscrita.TINTA, x, pdf.y);
            pdf.y -= 46;
        }
        pdf.y -= 4;
        pdf.retangulo(x, pdf.y + 14, 56, 2, PdfEscrita.OURO);
        pdf.y -= 14;
        pdf.texto("Linha do tempo dos marcos das Pioneiras", pdf.serifItalico, 15, PdfEscrita.VINHO, x, pdf.y);
        pdf.y -= 38;

        if (!l.marcos().isEmpty()) {
            List<Integer> anos = l.marcos().stream().map(LinhaDoTempo.Marco::ano).filter(Objects::nonNull).toList();
            List<String> partes = new ArrayList<>();
            partes.add(num(l.marcos().size()) + (l.marcos().size() == 1 ? " marco" : " marcos"));
            partes.add(num(l.atletas()) + (l.atletas() == 1 ? " atleta" : " atletas"));
            if (l.modalidades() > 0) partes.add(num(l.modalidades()) + (l.modalidades() == 1 ? " modalidade" : " modalidades"));
            if (!anos.isEmpty()) {
                int ini = anos.stream().min(Integer::compare).get();
                int fim = anos.stream().max(Integer::compare).get();
                partes.add(ini == fim ? String.valueOf(ini) : "de " + ini + " a " + fim);
            }
            pdf.texto(String.join("   ·   ", partes), pdf.sansMedio, 10, PdfEscrita.TINTA_SUAVE, x, pdf.y);
            pdf.y -= 34;
        }

        String intro = "Esta linha do tempo reúne marcos da presença das mulheres brasileiras no esporte registrados "
                + "pela curadoria do Acervo Carmen Lydia. Cada marco é uma primeira vez documentada, com a fonte de "
                + "pesquisa indicada. A ordem é cronológica e nenhuma atleta tem destaque sobre outra: essa história "
                + "foi construída por muitas mulheres, inclusive pelas adversárias, colegas e treinadoras que tornaram "
                + "cada conquista possível.";
        for (String linha : pdf.quebrar(intro, pdf.sans, 10.5f, w - 60)) {
            pdf.texto(linha, pdf.sans, 10.5f, PdfEscrita.TINTA_SUAVE, x, pdf.y);
            pdf.y -= 16;
        }

        if (l.incluiRascunhos()) {
            pdf.y -= 14;
            String aviso = "VERSÃO DE TRABALHO · INCLUI MARCOS EM RASCUNHO";
            float aw = pdf.medirEspacado(aviso, pdf.sansForte, 7.5f, 1.2f) + 20;
            pdf.retangulo(x, pdf.y - 6, aw, 20, PdfEscrita.VINHO);
            pdf.textoEspacado(aviso, pdf.sansForte, 7.5f, Color.WHITE, x + 10, pdf.y + 1, 1.2f);
        }

        pdf.texto("Gerado em " + dataExtenso(l.geradoEm()), pdf.sans, 8.5f, PdfEscrita.APAGADO, x, 64);
        pdf.textoDireita("acervodaatletabrasileira.com.br", pdf.sansMedio, 8.5f, PdfEscrita.OURO_TEXTO,
                PdfEscrita.A4.getWidth() - PdfEscrita.MARGEM_X - 8, 64);
    }

    private void decada(PdfEscrita pdf, Integer decada, boolean primeira) {
        if (!primeira) pdf.y -= 10;
        pdf.garantir(150);
        pdf.y -= 26;
        String titulo = decada == null ? "Sem data definida" : "Anos " + decada;
        pdf.texto(titulo, pdf.serif, 22, PdfEscrita.VINHO, PdfEscrita.MARGEM_X, pdf.y);
        float tw = pdf.medir(titulo, pdf.serif, 22);
        pdf.retangulo(PdfEscrita.MARGEM_X + tw + 12, pdf.y + 7, pdf.largura() - tw - 12, 0.8f, PdfEscrita.OURO);
        pdf.y -= 16;
    }

    private void marco(PdfEscrita pdf, LinhaDoTempo.Marco m, PDImageXObject img) {
        float x = PdfEscrita.MARGEM_X;
        float colEsq = 82;
        float xTexto = x + colEsq + 18;
        float wTexto = pdf.largura() - colEsq - 18;
        float lead = 14.5f;

        // Altura do começo do marco (título + meta + 3 linhas) fica junta na página
        float alturaTitulo = pdf.alturaParagrafo(m.titulo(), pdf.serifForte, 13.5f, wTexto, 18);
        float minimo = Math.max(alturaTitulo + 22 + 3 * lead, img != null ? 100 : 50);
        pdf.garantir(minimo + 16);
        pdf.y -= 16;

        float topo = pdf.y;
        var paginaInicio = pdf.pagina;
        // Coluna da esquerda: ano, data e imagem
        String ano = m.ano() != null ? String.valueOf(m.ano()) : "s/d";
        pdf.texto(ano, pdf.serifForte, 20, PdfEscrita.OURO_TEXTO, x, topo - 18);
        float yEsq = topo - 18;
        if (m.dataTexto() != null && !m.dataTexto().equals(ano)) {
            for (String linha : pdf.quebrar(m.dataTexto(), pdf.sans, 7.5f, colEsq)) {
                yEsq -= 11;
                pdf.texto(linha, pdf.sans, 7.5f, PdfEscrita.APAGADO, x, yEsq);
            }
        }
        if (img != null) {
            float lado = 64;
            yEsq -= 10 + lado;
            pdf.imagem(img, x, yEsq, lado, lado);
            if (m.creditoImagem() != null) {
                for (String linha : pdf.quebrar(m.creditoImagem(), pdf.sans, 6, colEsq)) {
                    yEsq -= 8;
                    pdf.texto(linha, pdf.sans, 6, PdfEscrita.APAGADO, x, yEsq);
                }
            }
        }
        float baseEsq = yEsq;
        // Fio e ponto da linha do tempo
        float xFio = x + colEsq + 6;
        pdf.circulo(xFio, topo - 12, 3.2f, PdfEscrita.OURO);

        // Coluna da direita
        pdf.paragrafo(m.titulo(), pdf.serifForte, 13.5f, PdfEscrita.TINTA, xTexto, wTexto, 18);
        List<String> meta = new ArrayList<>();
        if (m.atleta() != null) meta.add(m.atleta());
        if (m.modalidade() != null) meta.add(m.modalidade());
        if (!meta.isEmpty()) {
            pdf.paragrafo(String.join("  ·  ", meta), pdf.sansMedio, 9, PdfEscrita.OURO_TEXTO, xTexto, wTexto, 14);
        }
        if (!m.publicado()) {
            pdf.garantir(16);
            pdf.y -= 14;
            pdf.retangulo(xTexto, pdf.y - 3, pdf.medirEspacado("RASCUNHO", pdf.sansForte, 6.5f, 1) + 10, 12, PdfEscrita.VINHO);
            pdf.textoEspacado("RASCUNHO", pdf.sansForte, 6.5f, Color.WHITE, xTexto + 5, pdf.y, 1);
        }
        pdf.y -= 4;
        for (String par : m.descricao()) {
            pdf.paragrafo(par, pdf.sans, 9.5f, PdfEscrita.TINTA_SUAVE, xTexto, wTexto, lead);
            pdf.y -= 4;
        }
        if (m.fonte() != null || m.linkFonte() != null) {
            String fonte = "Fonte: " + (m.fonte() != null ? m.fonte() : m.linkFonte());
            pdf.y -= 2;
            pdf.paragrafo(fonte, pdf.serifItalico, 8.5f, PdfEscrita.APAGADO, xTexto, wTexto, 12);
            if (m.linkFonte() != null && m.fonte() != null) {
                float antes = pdf.y;
                pdf.paragrafo(m.linkFonte(), pdf.sans, 7.5f, PdfEscrita.OURO_TEXTO, xTexto, wTexto, 11);
                if (pdf.y < antes) {
                    pdf.link(m.linkFonte(), xTexto, pdf.y, wTexto, antes - pdf.y);
                }
            }
        }
        // Se a coluna da esquerda ficou mais alta (na mesma página), desce até ela
        if (pdf.pagina == paginaInicio && pdf.y > baseEsq) {
            pdf.y = baseEsq;
        }
        pdf.y -= 8;
        pdf.retangulo(xTexto, pdf.y, wTexto, 0.5f, PdfEscrita.LINHA);
    }

    private void fechamento(PdfEscrita pdf, LinhaDoTempo l) {
        pdf.garantir(120);
        pdf.y -= 34;
        float x = PdfEscrita.MARGEM_X;
        pdf.textoEspacado("SOBRE ESTE DOCUMENTO", pdf.sansForte, 7.5f, PdfEscrita.OURO_TEXTO, x, pdf.y, 1.4f);
        pdf.y -= 6;
        String texto = "Documento gerado a partir dos marcos cadastrados no Acervo Carmen Lydia"
                + (l.incluiRascunhos() ? ", incluindo os que ainda estão em rascunho" : ", somente os publicados")
                + ". As fontes de pesquisa de cada marco aparecem logo abaixo dele. Correções e novas informações são "
                + "bem-vindas e podem ser enviadas à curadoria pelo site acervodaatletabrasileira.com.br.";
        pdf.paragrafo(texto, pdf.sans, 8.5f, PdfEscrita.TINTA_SUAVE, x, pdf.largura(), 13);
    }

    /* =====================================================
       IMAGENS (fotos dos marcos e das atletas)
       ===================================================== */

    private Map<String, byte[]> baixarImagens(List<LinhaDoTempo.Marco> marcos) {
        Set<String> urls = new LinkedHashSet<>();
        marcos.forEach(m -> {
            if (m.imagemUrl() != null) urls.add(m.imagemUrl());
        });
        Map<String, CompletableFuture<byte[]>> pedidos = new HashMap<>();
        for (String url : urls) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(miniatura(url)))
                        .timeout(Duration.ofSeconds(8)).GET().build();
                pedidos.put(url, http.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
                        .thenApply(r -> r.statusCode() == 200 ? r.body() : null)
                        .exceptionally(e -> null));
            } catch (IllegalArgumentException e) {
                // URL inválida: segue sem imagem
            }
        }
        Map<String, byte[]> saida = new HashMap<>();
        pedidos.forEach((url, f) -> {
            try {
                byte[] b = f.get(10, TimeUnit.SECONDS);
                if (b != null && b.length > 0) saida.put(url, b);
            } catch (Exception e) {
                log.debug("Imagem do marco indisponível: {}", url);
            }
        });
        return saida;
    }

    /** Pede ao Cloudinary um quadrado pequeno em JPG, centrado no rosto. */
    static String miniatura(String url) {
        String marca = "/image/upload/";
        int i = url.indexOf(marca);
        if (url.contains("res.cloudinary.com") && i > 0) {
            return url.substring(0, i + marca.length()) + "c_fill,g_face,w_240,h_240,q_auto,f_jpg/"
                    + url.substring(i + marca.length());
        }
        return url;
    }

    private PDImageXObject imagemPdf(PdfEscrita pdf, String url, Map<String, byte[]> fotos,
                                     Map<String, PDImageXObject> cache) {
        if (url == null || !fotos.containsKey(url)) return null;
        if (cache.containsKey(url)) return cache.get(url);
        PDImageXObject img = null;
        try {
            img = PDImageXObject.createFromByteArray(pdf.doc, fotos.get(url), "marco");
        } catch (Exception e) {
            log.debug("Imagem não pôde ser lida: {}", url);
        }
        cache.put(url, img);
        return img;
    }

    /* =====================================================
       FORMATOS
       ===================================================== */

    static String num(long n) {
        return NumberFormat.getIntegerInstance(PT_BR).format(n);
    }

    static String pct(double v) {
        NumberFormat f = NumberFormat.getPercentInstance(PT_BR);
        f.setMaximumFractionDigits(v > 0 && v < 0.1 ? 1 : 0);
        return f.format(v);
    }

    static String dataExtenso(ZonedDateTime d) {
        return DATA_EXTENSO.format(d);
    }
}
