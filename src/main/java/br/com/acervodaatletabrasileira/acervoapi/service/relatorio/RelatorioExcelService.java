package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import org.apache.poi.common.usermodel.HyperlinkType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.ConditionalFormattingRule;
import org.apache.poi.ss.usermodel.ConditionalFormattingThreshold.RangeType;
import org.apache.poi.ss.usermodel.DataBarFormatting;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.SheetConditionalFormatting;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFHyperlink;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Gera as planilhas (.xlsx) do Admin com a identidade visual do Acervo. */
@Service
public class RelatorioExcelService {

    private static final String FONTE_TITULO = "Georgia";
    private static final String FONTE_CORPO = "Calibri";

    /* =====================================================
       PANORAMA
       ===================================================== */

    public byte[] panorama(PanoramaAcervo p) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Estilos e = new Estilos(wb);

            // Resumo
            XSSFSheet resumo = wb.createSheet("Resumo");
            resumo.setDisplayGridlines(false);
            resumo.setColumnWidth(0, 2 * 256);
            resumo.setColumnWidth(1, 46 * 256);
            resumo.setColumnWidth(2, 16 * 256);
            int r = cabecalho(resumo, e, "Panorama do acervo",
                    "Acervo Carmen Brandão da Mulher Brasileira no Esporte · gerado em "
                            + RelatorioPdfService.dataExtenso(p.geradoEm()), 2);
            r = cabecalhoTabela(resumo, e, r, "Indicador", "Total");
            Object[][] kpis = {
                    {"Atletas no acervo", p.totalAtletas()},
                    {"Estados representados (de 27)", p.estadosRepresentados()},
                    {"Cidades natais", p.cidadesRepresentadas()},
                    {"Modalidades com atletas", p.modalidadesRepresentadas()},
                    {"Modalidades cadastradas no acervo", p.modalidadesNoAcervo()},
                    {"Itens públicos no acervo", p.itensPublicos()},
                    {"Marcos publicados na linha do tempo", p.marcosPublicados()},
                    {"Atletas na seção Pioneiras", p.atletasNaSecaoPioneiras()},
                    {"Atletas com cidade natal informada", p.atletasComCidadeNatal()},
                    {"Atletas com modalidade informada", p.atletasComModalidade()},
            };
            for (Object[] k : kpis) {
                Row row = resumo.createRow(r++);
                row.setHeightInPoints(20);
                celula(row, 1, (String) k[0], e.texto);
                Cell c = row.createCell(2);
                c.setCellValue(((Number) k[1]).doubleValue());
                c.setCellStyle(e.numeroDestaque);
            }
            r++;
            r = notas(resumo, e, r, 1, 2, "COMO LER", List.of(
                    "Contamos as atletas com perfil público no acervo; cadastros aguardando aprovação ou recusados ficam de fora.",
                    "Estado, região e cidade vêm da cidade natal informada no cadastro.",
                    "Uma atleta pode ter mais de uma modalidade, então a soma por modalidade pode passar do total.",
                    "Os dados mudam à medida que a curadoria cadastra novas atletas: este retrato vale para a data em que foi gerado."
            ));

            tabela(wb, e, "Por região", "Atletas por região", "Pela cidade natal informada no cadastro.",
                    "Região", false, p.porRegiao(), "% das atletas", null);
            XSSFSheet estados = tabela(wb, e, "Por estado", "Atletas por estado",
                    "Estados com atletas cadastradas, do maior para o menor número.",
                    "Estado", true, p.porEstado(), "% das atletas", null);
            if (!p.estadosSemAtletas().isEmpty()) {
                int ult = estados.getLastRowNum() + 2;
                notas(estados, e, ult, 1, 4, "OBSERVAÇÃO", List.of("Ainda sem atletas cadastradas: "
                        + String.join(", ", p.estadosSemAtletas()) + "."));
            }
            tabela(wb, e, "Por modalidade", "Atletas por modalidade",
                    "Uma atleta pode ter mais de uma modalidade, então a soma pode passar do total.",
                    "Modalidade", false, p.porModalidade(), "% das atletas", null);
            tabela(wb, e, "Por categoria", "Atletas por categoria", null,
                    "Categoria", false, p.porCategoria(), "% das atletas", null);
            tabela(wb, e, "Por cidade", "Atletas por cidade natal", null,
                    "Cidade (UF)", false, p.porCidade(), "% das atletas", null);
            tabela(wb, e, "Itens por tipo", "Itens públicos do acervo por tipo", null,
                    "Tipo", false, p.itensPorTipo(), "% dos itens", "Itens");

            // Lista de atletas
            XSSFSheet at = wb.createSheet("Atletas");
            at.setDisplayGridlines(false);
            int[] larguras = {2, 34, 30, 24, 6, 22, 14, 13, 16};
            for (int i = 0; i < larguras.length; i++) at.setColumnWidth(i, larguras[i] * 256);
            int ra = cabecalho(at, e, "Atletas do acervo", "Uma linha por atleta, em ordem alfabética.", 8);
            int inicioTabela = ra;
            ra = cabecalhoTabela(at, e, ra, "Nome", "Modalidades", "Cidade natal", "UF", "Estado", "Região",
                    "Categoria", "Seção Pioneiras");
            boolean zebra = false;
            for (PanoramaAcervo.AtletaLinha a : p.atletas()) {
                Row row = at.createRow(ra++);
                XSSFCellStyle st = zebra ? e.textoZebra : e.texto;
                celula(row, 1, a.nome(), zebra ? e.textoForteZebra : e.textoForte);
                celula(row, 2, a.modalidades(), st);
                celula(row, 3, a.cidade(), st);
                celula(row, 4, a.uf(), st);
                celula(row, 5, a.estado(), st);
                celula(row, 6, a.regiao(), st);
                celula(row, 7, a.categoria(), st);
                celula(row, 8, a.naSecaoPioneiras() ? "Sim" : "", st);
                zebra = !zebra;
            }
            at.createFreezePane(0, inicioTabela + 1);
            if (ra > inicioTabela + 1) {
                at.setAutoFilter(new CellRangeAddress(inicioTabela, ra - 1, 1, 8));
            }

            wb.forEach(sh -> paraImpressao((XSSFSheet) sh, sh == at));
            return salvar(wb);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private XSSFSheet tabela(XSSFWorkbook wb, Estilos e, String aba, String titulo, String subtitulo,
                             String rotuloColuna, boolean comSigla, List<PanoramaAcervo.Contagem> linhas,
                             String rotuloPct, String rotuloQtd) {
        XSSFSheet s = wb.createSheet(aba);
        s.setDisplayGridlines(false);
        s.setColumnWidth(0, 2 * 256);
        int col = 1;
        if (comSigla) s.setColumnWidth(col++, 7 * 256);
        s.setColumnWidth(col, 34 * 256);
        s.setColumnWidth(col + 1, 14 * 256);
        s.setColumnWidth(col + 2, 16 * 256);
        int ultimaCol = col + 2;
        int r = cabecalho(s, e, titulo, subtitulo, ultimaCol);
        int inicio = r;
        String qtd = rotuloQtd != null ? rotuloQtd : "Atletas";
        r = comSigla
                ? cabecalhoTabela(s, e, r, "UF", rotuloColuna, qtd, rotuloPct)
                : cabecalhoTabela(s, e, r, rotuloColuna, qtd, rotuloPct);
        boolean zebra = false;
        for (PanoramaAcervo.Contagem c : linhas) {
            Row row = s.createRow(r++);
            row.setHeightInPoints(18);
            int k = 1;
            boolean semInfo = RelatorioDadosService.NAO_INFORMADO.equals(c.rotulo());
            if (comSigla) celula(row, k++, c.codigo() != null ? c.codigo() : "", zebra ? e.textoForteZebra : e.textoForte);
            celula(row, k++, c.rotulo(), semInfo ? e.textoApagado : (zebra ? e.textoZebra : e.texto));
            Cell n = row.createCell(k++);
            n.setCellValue(c.quantidade());
            n.setCellStyle(zebra ? e.numeroZebra : e.numero);
            Cell pc = row.createCell(k);
            pc.setCellValue(c.percentual());
            pc.setCellStyle(zebra ? e.pctZebra : e.pct);
            zebra = !zebra;
        }
        if (linhas.isEmpty()) {
            Row row = s.createRow(r++);
            celula(row, 1, "Ainda não há dados para esta tabela.", e.textoApagado);
        } else {
            int colQtd = comSigla ? 3 : 2;
            barrasDeDados(s, inicio + 1, r - 1, colQtd);
        }
        s.createFreezePane(0, inicio + 1);
        return s;
    }

    /* =====================================================
       LINHA DO TEMPO
       ===================================================== */

    public byte[] linhaDoTempo(LinhaDoTempo l) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Estilos e = new Estilos(wb);
            XSSFSheet s = wb.createSheet("Linha do tempo");
            s.setDisplayGridlines(false);
            int[] larguras = {2, 8, 10, 18, 40, 24, 16, 70, 34, 30, 12};
            for (int i = 0; i < larguras.length; i++) s.setColumnWidth(i, larguras[i] * 256);
            String sub = "Marcos das Pioneiras em ordem cronológica"
                    + (l.incluiRascunhos() ? ", incluindo rascunhos" : "")
                    + " · gerado em " + RelatorioPdfService.dataExtenso(l.geradoEm());
            int r = cabecalho(s, e, "A mulher brasileira no esporte ao longo do tempo", sub, 10);
            int inicio = r;
            r = cabecalhoTabela(s, e, r, "Ano", "Década", "Data", "Marco", "Atleta", "Modalidade", "Descrição",
                    "Fonte", "Link da fonte", "Status");
            boolean zebra = false;
            for (LinhaDoTempo.Marco m : l.marcos()) {
                Row row = s.createRow(r++);
                XSSFCellStyle txt = zebra ? e.textoLongoZebra : e.textoLongo;
                Cell ano = row.createCell(1);
                if (m.ano() != null) ano.setCellValue(m.ano());
                ano.setCellStyle(zebra ? e.anoZebra : e.ano);
                Cell dec = row.createCell(2);
                if (m.decada() != null) dec.setCellValue("Anos " + m.decada());
                dec.setCellStyle(txt);
                celula(row, 3, nz(m.dataTexto()), txt);
                celula(row, 4, m.titulo(), zebra ? e.textoForteLongoZebra : e.textoForteLongo);
                celula(row, 5, nz(m.atleta()), txt);
                celula(row, 6, nz(m.modalidade()), txt);
                celula(row, 7, String.join("\n\n", m.descricao()), txt);
                celula(row, 8, nz(m.fonte()), txt);
                Cell link = row.createCell(9);
                if (m.linkFonte() != null) {
                    link.setCellValue(m.linkFonte());
                    if (m.linkFonte().startsWith("http")) {
                        try {
                            XSSFHyperlink h = wb.getCreationHelper().createHyperlink(HyperlinkType.URL);
                            h.setAddress(m.linkFonte());
                            link.setHyperlink(h);
                        } catch (IllegalArgumentException ignored) {
                            // endereço inválido: fica só o texto
                        }
                    }
                }
                link.setCellStyle(zebra ? e.linkZebra : e.link);
                celula(row, 10, m.publicado() ? "Publicado" : "Rascunho", txt);
                zebra = !zebra;
            }
            if (l.marcos().isEmpty()) {
                Row row = s.createRow(r++);
                celula(row, 1, "Ainda não há marcos publicados na linha do tempo.", e.textoApagado);
            }
            s.createFreezePane(0, inicio + 1);
            if (!l.marcos().isEmpty()) s.setAutoFilter(new CellRangeAddress(inicio, r - 1, 1, 10));
            paraImpressao(s, true);
            return salvar(wb);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /* =====================================================
       APOIO
       ===================================================== */

    private int cabecalho(XSSFSheet s, Estilos e, String titulo, String subtitulo, int ultimaCol) {
        Row faixa = s.createRow(0);
        faixa.setHeightInPoints(8);
        for (int c = 0; c <= ultimaCol; c++) faixa.createCell(c).setCellStyle(e.faixa);
        Row marca = s.createRow(1);
        marca.setHeightInPoints(22);
        celula(marca, 1, "ACERVO CARMEN BRANDÃO", e.marca);
        Row t = s.createRow(2);
        t.setHeightInPoints(34);
        celula(t, 1, titulo, e.titulo);
        int r = 3;
        if (subtitulo != null) {
            Row st = s.createRow(r++);
            st.setHeightInPoints(18);
            celula(st, 1, subtitulo, e.subtitulo);
        }
        return r + 1;
    }

    private int cabecalhoTabela(XSSFSheet s, Estilos e, int r, String... colunas) {
        Row h = s.createRow(r);
        h.setHeightInPoints(22);
        for (int i = 0; i < colunas.length; i++) celula(h, i + 1, colunas[i], e.cabecalho);
        return r + 1;
    }

    private int notas(XSSFSheet s, Estilos e, int r, int col, int ultimaCol, String rotulo, List<String> textos) {
        Row t = s.createRow(r++);
        celula(t, col, rotulo, e.marca);
        int largura = 0;
        for (int c = col; c <= ultimaCol; c++) largura += s.getColumnWidth(c) / 256;
        for (String n : textos) {
            Row row = s.createRow(r);
            int linhas = Math.max(1, (int) Math.ceil(n.length() / (largura * 1.05)));
            row.setHeightInPoints(Math.max(18, linhas * 13 + 5));
            celula(row, col, n, e.nota);
            if (ultimaCol > col) s.addMergedRegion(new CellRangeAddress(r, r, col, ultimaCol));
            r++;
        }
        return r;
    }

    private void barrasDeDados(XSSFSheet s, int primeira, int ultima, int col) {
        SheetConditionalFormatting scf = s.getSheetConditionalFormatting();
        ConditionalFormattingRule regra = scf.createConditionalFormattingRule(
                new XSSFColor(new byte[]{(byte) 201, (byte) 164, (byte) 92}, null));
        DataBarFormatting db = regra.getDataBarFormatting();
        db.getMinThreshold().setRangeType(RangeType.NUMBER);
        db.getMinThreshold().setValue(0d);
        db.getMaxThreshold().setRangeType(RangeType.MAX);
        db.setWidthMin(0);
        db.setWidthMax(100);
        scf.addConditionalFormatting(new CellRangeAddress[]{new CellRangeAddress(primeira, ultima, col, col)}, regra);
    }

    private static void paraImpressao(XSSFSheet s, boolean paisagem) {
        s.getPrintSetup().setLandscape(paisagem);
        s.getPrintSetup().setPaperSize(org.apache.poi.ss.usermodel.PrintSetup.A4_PAPERSIZE);
        s.setFitToPage(true);
        s.getPrintSetup().setFitWidth((short) 1);
        s.getPrintSetup().setFitHeight((short) 0);
        s.setHorizontallyCenter(true);
    }

    private static void celula(Row row, int col, String valor, XSSFCellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor == null ? "" : valor);
        c.setCellStyle(estilo);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static byte[] salvar(XSSFWorkbook wb) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        wb.write(out);
        return out.toByteArray();
    }

    /** Estilos da planilha: creme, dourado, vinho e tinta, como no site. */
    private static final class Estilos {
        final XSSFCellStyle faixa, marca, titulo, subtitulo, cabecalho, nota;
        final XSSFCellStyle texto, textoZebra, textoForte, textoForteZebra, textoApagado;
        final XSSFCellStyle textoLongo, textoLongoZebra, textoForteLongo, textoForteLongoZebra;
        final XSSFCellStyle numero, numeroZebra, numeroDestaque, pct, pctZebra, ano, anoZebra, link, linkZebra;

        Estilos(XSSFWorkbook wb) {
            XSSFColor creme = cor(246, 241, 231);
            XSSFColor ouro = cor(201, 164, 92);
            XSSFColor ouroTexto = cor(128, 98, 42);
            XSSFColor vinho = cor(140, 74, 61);
            XSSFColor tinta = cor(42, 33, 26);
            XSSFColor tintaSuave = cor(92, 81, 66);
            XSSFColor apagado = cor(107, 96, 75);
            XSSFColor linha = cor(216, 207, 184);
            XSSFColor branco = cor(255, 255, 255);

            faixa = wb.createCellStyle();
            preencher(faixa, ouro);

            marca = wb.createCellStyle();
            marca.setFont(fonte(wb, FONTE_CORPO, 9, true, false, ouroTexto));
            marca.setVerticalAlignment(VerticalAlignment.BOTTOM);

            titulo = wb.createCellStyle();
            titulo.setFont(fonte(wb, FONTE_TITULO, 20, false, false, tinta));
            titulo.setVerticalAlignment(VerticalAlignment.CENTER);

            subtitulo = wb.createCellStyle();
            subtitulo.setFont(fonte(wb, FONTE_CORPO, 10, false, false, apagado));

            cabecalho = wb.createCellStyle();
            preencher(cabecalho, vinho);
            cabecalho.setFont(fonte(wb, FONTE_CORPO, 10, true, false, branco));
            cabecalho.setVerticalAlignment(VerticalAlignment.CENTER);
            cabecalho.setIndention((short) 1);

            nota = wb.createCellStyle();
            nota.setFont(fonte(wb, FONTE_TITULO, 9, false, true, tintaSuave));
            nota.setWrapText(true);
            nota.setVerticalAlignment(VerticalAlignment.TOP);

            XSSFFont corpo = fonte(wb, FONTE_CORPO, 10, false, false, tinta);
            XSSFFont corpoForte = fonte(wb, FONTE_CORPO, 10, true, false, tinta);

            texto = base(wb, corpo, null, linha);
            textoZebra = base(wb, corpo, creme, linha);
            textoForte = base(wb, corpoForte, null, linha);
            textoForteZebra = base(wb, corpoForte, creme, linha);
            textoApagado = base(wb, fonte(wb, FONTE_CORPO, 10, false, true, apagado), null, linha);

            textoLongo = longo(base(wb, corpo, null, linha));
            textoLongoZebra = longo(base(wb, corpo, creme, linha));
            textoForteLongo = longo(base(wb, fonte(wb, FONTE_TITULO, 10, true, false, tinta), null, linha));
            textoForteLongoZebra = longo(base(wb, fonte(wb, FONTE_TITULO, 10, true, false, tinta), creme, linha));

            short inteiro = wb.createDataFormat().getFormat("#,##0");
            short porcentagem = wb.createDataFormat().getFormat("0.0%");
            numero = base(wb, corpoForte, null, linha);
            numero.setDataFormat(inteiro);
            numeroZebra = base(wb, corpoForte, creme, linha);
            numeroZebra.setDataFormat(inteiro);
            numeroDestaque = base(wb, fonte(wb, FONTE_TITULO, 12, true, false, tinta), null, linha);
            numeroDestaque.setDataFormat(inteiro);
            pct = base(wb, fonte(wb, FONTE_CORPO, 10, false, false, apagado), null, linha);
            pct.setDataFormat(porcentagem);
            pctZebra = base(wb, fonte(wb, FONTE_CORPO, 10, false, false, apagado), creme, linha);
            pctZebra.setDataFormat(porcentagem);

            ano = longo(base(wb, fonte(wb, FONTE_TITULO, 12, true, false, ouroTexto), null, linha));
            ano.setAlignment(HorizontalAlignment.LEFT);
            anoZebra = longo(base(wb, fonte(wb, FONTE_TITULO, 12, true, false, ouroTexto), creme, linha));
            anoZebra.setAlignment(HorizontalAlignment.LEFT);

            XSSFFont fonteLink = fonte(wb, FONTE_CORPO, 9, false, false, ouroTexto);
            fonteLink.setUnderline(XSSFFont.U_SINGLE);
            link = longo(base(wb, fonteLink, null, linha));
            linkZebra = longo(base(wb, fonteLink, creme, linha));
        }

        private static XSSFCellStyle base(XSSFWorkbook wb, XSSFFont f, XSSFColor fundo, XSSFColor borda) {
            XSSFCellStyle s = wb.createCellStyle();
            s.setFont(f);
            s.setVerticalAlignment(VerticalAlignment.CENTER);
            s.setIndention((short) 1);
            if (fundo != null) preencher(s, fundo);
            s.setBorderBottom(BorderStyle.THIN);
            s.setBottomBorderColor(borda);
            return s;
        }

        private static XSSFCellStyle longo(XSSFCellStyle s) {
            s.setWrapText(true);
            s.setVerticalAlignment(VerticalAlignment.TOP);
            return s;
        }

        private static void preencher(XSSFCellStyle s, XSSFColor c) {
            s.setFillForegroundColor(c);
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }

        private static XSSFFont fonte(XSSFWorkbook wb, String nome, int tam, boolean negrito, boolean italico, XSSFColor cor) {
            XSSFFont f = wb.createFont();
            f.setFontName(nome);
            f.setFontHeightInPoints((short) tam);
            f.setBold(negrito);
            f.setItalic(italico);
            f.setColor(cor);
            return f;
        }

        private static XSSFColor cor(int r, int g, int b) {
            return new XSSFColor(new byte[]{(byte) r, (byte) g, (byte) b}, null);
        }
    }
}
