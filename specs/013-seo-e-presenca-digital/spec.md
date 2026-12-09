# 013 — SEO e presença digital: especificação

- **Status:** entregue entre 05 e 07/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O site é uma SPA: todo link entregava o mesmo `index.html`. O Google e as prévias de link (WhatsApp, redes sociais) viam só a descrição geral do Acervo, sem nome, foto nem biografia da atleta. O Search Console apontou páginas sem canônica e "rastreadas, mas não indexadas". Faltavam também logo, ícones e imagem de compartilhamento próprios, a página que explica a tecnologia estava desatualizada e o editor não aceitava vídeos.

## Histórias de usuária

- Como **pessoa que compartilha um perfil no WhatsApp**, quero que a prévia mostre o nome, a foto e o começo da biografia da atleta.
- Como **pesquisadora**, quero encontrar as atletas do Acervo pelo Google.
- Como **curadora**, quero incorporar vídeos do YouTube nas biografias e nos marcos.

## Requisitos funcionais

- **RF-01.** Cada perfil de atleta, modalidade, marco e página fixa tem título, descrição, imagem, canônica e dados estruturados (JSON-LD) próprios.
- **RF-02.** Robôs recebem o HTML já com as meta tags e o texto principal; pessoas seguem para a SPA.
- **RF-03.** Um `sitemap.xml` é gerado a partir da API pública, e um `robots.txt` bloqueia admin, painel e login.
- **RF-04.** Logo, ícones do navegador, manifesto e imagem de compartilhamento (1200×630) com a identidade do Acervo.
- **RF-05.** A página Arquitetura mostra o que está de fato construído, conferido no código.
- **RF-06.** Colar um link do YouTube numa linha vazia do editor incorpora o vídeo.

## Regras de negócio

- **RN-01.** Se a API demorar (Render dormindo), o robô recebe o HTML padrão, sem erro.
- **RN-02.** Só o player do YouTube (`/embed/`, domínio sem cookies) é aceito como iframe; qualquer outro é removido.
- **RN-03.** Páginas privadas (download de licença, painel) ficam fora dos buscadores.

## Critérios de aceite

- **CA-01.** Dado o robô do WhatsApp em `/atleta/aida-dos-santos`, então recebe título, descrição, foto, canônica e JSON-LD corretos.
- **CA-02.** Dado um navegador comum, então o middleware não interfere.
- **CA-03.** Dado um iframe de outro site ou um atributo `onerror` no texto, então são removidos.

## Princípios da constituição envolvidos

- Artigo 5 (sanitização), Artigo 6 (middleware no plano gratuito da Vercel) e Artigo 7 (canônicas e 301).
