package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pequeno motor de layout sobre o PDFBox, com a identidade visual do Acervo:
 * creme, dourado e vinho; Fraunces nos títulos e Inter no corpo (fontes
 * embutidas, licença SIL OFL). Cuida de quebra de linha, de página e do rodapé.
 */
class PdfEscrita implements AutoCloseable {

    /* Paleta do site (index.css) */
    static final Color CREME = new Color(246, 241, 231);
    static final Color CREME_CLARO = new Color(252, 250, 245);
    static final Color TINTA = new Color(42, 33, 26);
    static final Color TINTA_SUAVE = new Color(92, 81, 66);
    static final Color APAGADO = new Color(107, 96, 75);
    static final Color OURO = new Color(201, 164, 92);
    static final Color OURO_FUNDO = new Color(156, 122, 60);
    static final Color OURO_TEXTO = new Color(128, 98, 42);
    static final Color VINHO = new Color(140, 74, 61);
    static final Color LINHA = new Color(216, 207, 184);
    static final Color FAIXA = new Color(236, 228, 211);

    static final PDRectangle A4 = PDRectangle.A4;
    static final float MARGEM_X = 56;
    static final float TOPO = 64;
    static final float BASE = 70;

    private static final Map<String, byte[]> CACHE_FONTES = new HashMap<>();

    final PDDocument doc;
    final PDFont serif;
    final PDFont serifForte;
    final PDFont serifItalico;
    final PDFont sans;
    final PDFont sansMedio;
    final PDFont sansForte;

    private final String tituloRodape;
    private final Map<PDFont, Map<Integer, Boolean>> glifos = new HashMap<>();
    private final List<PDPage> paginasSemRodape = new ArrayList<>();

    PDPage pagina;
    PDPageContentStream cs;
    float y;

    PdfEscrita(String tituloDocumento, String tituloRodape) {
        try {
            this.doc = new PDDocument();
            this.doc.getDocumentInformation().setTitle(tituloDocumento);
            this.doc.getDocumentInformation().setAuthor("Acervo Carmen Brandão");
            this.doc.getDocumentInformation().setCreator("Acervo Carmen Brandão — Admin");
            this.serif = fonte("Fraunces_400Regular.ttf");
            this.serifForte = fonte("Fraunces_600SemiBold.ttf");
            this.serifItalico = fonte("Fraunces_400Regular_Italic.ttf");
            this.sans = fonte("Inter_400Regular.ttf");
            this.sansMedio = fonte("Inter_500Medium.ttf");
            this.sansForte = fonte("Inter_600SemiBold.ttf");
            this.tituloRodape = tituloRodape;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private PDFont fonte(String arquivo) throws IOException {
        byte[] bytes;
        synchronized (CACHE_FONTES) {
            bytes = CACHE_FONTES.get(arquivo);
            if (bytes == null) {
                try (InputStream in = PdfEscrita.class.getResourceAsStream("/fonts/" + arquivo)) {
                    if (in == null) throw new IOException("Fonte não encontrada: " + arquivo);
                    bytes = in.readAllBytes();
                }
                CACHE_FONTES.put(arquivo, bytes);
            }
        }
        return PDType0Font.load(doc, new java.io.ByteArrayInputStream(bytes), true);
    }

    float largura() {
        return A4.getWidth() - 2 * MARGEM_X;
    }

    /* =====================================================
       PÁGINAS
       ===================================================== */

    /** Página interna: fundo creme bem claro, fio dourado no topo e rodapé. */
    void novaPagina() {
        novaPagina(CREME_CLARO, true);
    }

    void novaPagina(Color fundo, boolean comRodape) {
        try {
            if (cs != null) cs.close();
            pagina = new PDPage(A4);
            doc.addPage(pagina);
            cs = new PDPageContentStream(doc, pagina);
            retangulo(0, 0, A4.getWidth(), A4.getHeight(), fundo);
            if (comRodape) {
                retangulo(MARGEM_X, A4.getHeight() - 36, largura(), 0.8f, OURO);
                paginasSemRodape.add(pagina);
            }
            y = A4.getHeight() - TOPO;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Garante altura livre; senão abre outra página. Devolve true se abriu. */
    boolean garantir(float altura) {
        if (y - altura < BASE) {
            novaPagina();
            return true;
        }
        return false;
    }

    float espacoLivre() {
        return y - BASE;
    }

    /* =====================================================
       DESENHO
       ===================================================== */

    void retangulo(float x, float yBase, float w, float h, Color cor) {
        try {
            cs.setNonStrokingColor(cor);
            cs.addRect(x, yBase, w, h);
            cs.fill();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void circulo(float cx, float cy, float r, Color cor) {
        try {
            final float k = 0.5523f * r;
            cs.setNonStrokingColor(cor);
            cs.moveTo(cx, cy + r);
            cs.curveTo(cx + k, cy + r, cx + r, cy + k, cx + r, cy);
            cs.curveTo(cx + r, cy - k, cx + k, cy - r, cx, cy - r);
            cs.curveTo(cx - k, cy - r, cx - r, cy - k, cx - r, cy);
            cs.curveTo(cx - r, cy + k, cx - k, cy + r, cx, cy + r);
            cs.fill();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void imagem(PDImageXObject img, float x, float yBase, float w, float h) {
        try {
            cs.drawImage(img, x, yBase, w, h);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Escreve uma linha (sem quebra) com a linha de base em yBase. */
    void texto(String s, PDFont f, float tam, Color cor, float x, float yBase) {
        String limpo = limpar(s, f);
        if (limpo.isEmpty()) return;
        try {
            cs.beginText();
            cs.setFont(f, tam);
            cs.setNonStrokingColor(cor);
            cs.newLineAtOffset(x, yBase);
            cs.showText(limpo);
            cs.endText();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Texto com espaçamento entre letras (rótulos em caixa alta). */
    void textoEspacado(String s, PDFont f, float tam, Color cor, float x, float yBase, float espaco) {
        String limpo = limpar(s, f);
        try {
            cs.beginText();
            cs.setFont(f, tam);
            cs.setNonStrokingColor(cor);
            cs.setCharacterSpacing(espaco);
            cs.newLineAtOffset(x, yBase);
            cs.showText(limpo);
            cs.setCharacterSpacing(0);
            cs.endText();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void textoDireita(String s, PDFont f, float tam, Color cor, float xDireita, float yBase) {
        texto(s, f, tam, cor, xDireita - medir(s, f, tam), yBase);
    }

    float medir(String s, PDFont f, float tam) {
        try {
            return f.getStringWidth(limpar(s, f)) / 1000f * tam;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    float medirEspacado(String s, PDFont f, float tam, float espaco) {
        String limpo = limpar(s, f);
        return medir(limpo, f, tam) + espaco * Math.max(0, limpo.length() - 1);
    }

    /** Quebra o texto em linhas que cabem na largura. */
    List<String> quebrar(String s, PDFont f, float tam, float larguraMax) {
        List<String> linhas = new ArrayList<>();
        String limpo = limpar(s, f);
        if (limpo.isEmpty()) return linhas;
        StringBuilder atual = new StringBuilder();
        for (String palavra : limpo.split(" ")) {
            if (palavra.isEmpty()) continue;
            String tentativa = atual.isEmpty() ? palavra : atual + " " + palavra;
            if (medir(tentativa, f, tam) <= larguraMax) {
                atual.setLength(0);
                atual.append(tentativa);
                continue;
            }
            if (!atual.isEmpty()) linhas.add(atual.toString());
            // Palavra maior que a linha (ex.: URL longa): corta por caracteres
            String resto = palavra;
            while (medir(resto, f, tam) > larguraMax && resto.length() > 1) {
                int corte = resto.length() - 1;
                while (corte > 1 && medir(resto.substring(0, corte), f, tam) > larguraMax) corte--;
                linhas.add(resto.substring(0, corte));
                resto = resto.substring(corte);
            }
            atual.setLength(0);
            atual.append(resto);
        }
        if (!atual.isEmpty()) linhas.add(atual.toString());
        return linhas;
    }

    /**
     * Parágrafo que flui pelas páginas, a partir de y (linha de cima).
     * Devolve a altura ocupada na última página.
     */
    void paragrafo(String s, PDFont f, float tam, Color cor, float x, float larguraMax, float entrelinha) {
        for (String linha : quebrar(s, f, tam, larguraMax)) {
            garantir(entrelinha);
            y -= entrelinha;
            texto(linha, f, tam, cor, x, y + (entrelinha - tam) * 0.5f);
        }
    }

    float alturaParagrafo(String s, PDFont f, float tam, float larguraMax, float entrelinha) {
        return quebrar(s, f, tam, larguraMax).size() * entrelinha;
    }

    /** Área clicável (link) sobre um retângulo da página atual. */
    void link(String url, float x, float yBase, float w, float h) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        try {
            PDAnnotationLink a = new PDAnnotationLink();
            PDBorderStyleDictionary borda = new PDBorderStyleDictionary();
            borda.setWidth(0);
            a.setBorderStyle(borda);
            a.setRectangle(new PDRectangle(x, yBase, w, h));
            PDActionURI acao = new PDActionURI();
            acao.setURI(url);
            a.setAction(acao);
            pagina.getAnnotations().add(a);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Monograma "CB" do Acervo: C em tinta e B em dourado sobre uma linha de base. */
    void monograma(float x, float yBase, float tam) {
        float wc = medir("C", serif, tam);
        texto("C", serif, tam, TINTA, x, yBase);
        texto("B", serif, tam, OURO_FUNDO, x + wc * 0.62f, yBase);
        float wb = medir("B", serif, tam);
        retangulo(x - tam * 0.02f, yBase - tam * 0.12f, wc * 0.62f + wb + tam * 0.04f, Math.max(0.8f, tam * 0.028f), TINTA);
    }

    /* =====================================================
       FINALIZAÇÃO
       ===================================================== */

    byte[] finalizar() {
        try {
            if (cs != null) {
                cs.close();
                cs = null;
            }
            int total = paginasSemRodape.size();
            int n = 0;
            for (PDPage p : paginasSemRodape) {
                n++;
                try (PDPageContentStream rodape = new PDPageContentStream(doc, p,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PDPageContentStream anterior = cs;
                    cs = rodape;
                    retangulo(MARGEM_X, 44, largura(), 0.5f, LINHA);
                    textoEspacado("ACERVO CARMEN BRANDÃO", sansForte, 7, OURO_TEXTO, MARGEM_X, 30, 1.2f);
                    float xTitulo = MARGEM_X + medirEspacado("ACERVO CARMEN BRANDÃO", sansForte, 7, 1.2f) + 8;
                    texto("·  " + tituloRodape, sans, 7.5f, APAGADO, xTitulo, 30);
                    textoDireita(n + " / " + total, sansMedio, 7.5f, APAGADO, A4.getWidth() - MARGEM_X, 30);
                    cs = anterior;
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        try {
            if (cs != null) cs.close();
            doc.close();
        } catch (IOException ignored) {
            // nada a fazer
        }
    }

    /* =====================================================
       TEXTO SEGURO
       ===================================================== */

    /** Remove quebras e troca o que a fonte não desenha (evita erro do PDFBox). */
    String limpar(String s, PDFont f) {
        if (s == null) return "";
        String base = s.replace(' ', ' ').replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
        Map<Integer, Boolean> cache = glifos.computeIfAbsent(f, k -> new HashMap<>());
        StringBuilder sb = new StringBuilder(base.length());
        base.codePoints().forEach(cp -> {
            boolean ok = cache.computeIfAbsent(cp, c -> {
                try {
                    f.encode(new String(Character.toChars(c)));
                    return true;
                } catch (Exception e) {
                    return false;
                }
            });
            if (ok) {
                sb.appendCodePoint(cp);
            } else if (!Character.isISOControl(cp)) {
                sb.append(substituto(cp));
            }
        });
        return sb.toString();
    }

    private static String substituto(int cp) {
        return switch (cp) {
            case '‘', '’' -> "'";
            case '“', '”' -> "\"";
            case '–', '—' -> "-";
            case '…' -> "...";
            default -> "";
        };
    }
}
