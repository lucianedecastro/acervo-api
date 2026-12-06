package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converte o HTML do editor de texto (biografias, marcos) em parágrafos de texto
 * simples, para o PDF e a planilha.
 */
public final class TextoHtml {

    private static final Pattern FIM_DE_BLOCO =
            Pattern.compile("(?i)<\\s*(br\\s*/?|/p|/h[1-6]|/li|/div|/blockquote)\\s*>");
    private static final Pattern INICIO_ITEM = Pattern.compile("(?i)<\\s*li[^>]*>");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern ENTIDADE_NUMERICA = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    private TextoHtml() {}

    /** Parágrafos não vazios, sem tags. */
    public static List<String> paragrafos(String html) {
        List<String> saida = new ArrayList<>();
        if (html == null || html.isBlank()) return saida;
        String s = INICIO_ITEM.matcher(html).replaceAll("• ");
        s = FIM_DE_BLOCO.matcher(s).replaceAll("\n");
        s = TAG.matcher(s).replaceAll("");
        s = decodificar(s);
        for (String linha : s.split("\\r?\\n")) {
            String limpa = linha.replace(' ', ' ').replaceAll("[ \\t]+", " ").trim();
            if (!limpa.isEmpty()) saida.add(limpa);
        }
        return saida;
    }

    /** Texto corrido, parágrafos separados por linha em branco. */
    public static String texto(String html) {
        return String.join("\n\n", paragrafos(html));
    }

    private static String decodificar(String s) {
        Matcher m = ENTIDADE_NUMERICA.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            int cp;
            try {
                cp = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            } catch (NumberFormatException e) {
                cp = ' ';
            }
            if (!Character.isValidCodePoint(cp)) cp = ' ';
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
        }
        m.appendTail(sb);
        return sb.toString()
                .replace("&nbsp;", " ")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&ndash;", "–")
                .replace("&mdash;", "—")
                .replace("&ldquo;", "“")
                .replace("&rdquo;", "”")
                .replace("&lsquo;", "‘")
                .replace("&rsquo;", "’")
                .replace("&hellip;", "…")
                .replace("&amp;", "&");
    }
}
