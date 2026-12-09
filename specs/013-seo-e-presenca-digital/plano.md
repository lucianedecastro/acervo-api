# 013 — SEO e presença digital: plano técnico

Esta funcionalidade é só do site (`acervo-front`); a API entra como fonte dos dados públicos.

## Abordagem

Metadados montados num único módulo (`src/seo/metadados.ts`), usados de dois jeitos: no navegador, pelo hook `useSeo`; e para robôs, por um Routing Middleware da Vercel que injeta as tags no `index.html` antes de entregar.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Middleware da Vercel só para robôs, pelo user-agent | Migrar para SSR (Next.js) | Resolve o problema sem reescrever a SPA e cabe no plano gratuito. |
| Sitemap gerado da API com cache de 1 hora | Sitemap estático | Atletas novas entram sozinhas. |
| Páginas de lista com os links no HTML para robôs | Só o sitemap | Ajuda o Google a descobrir e valorizar as páginas internas. |
| `youtube-nocookie.com` e lista de permissão no sanitizador `htmlSeguro` | Aceitar qualquer iframe | Privacidade e segurança. |
| Logo como componente SVG inline que segue a cor do tema | PNG | Funciona em fundo claro, escuro e alto contraste. |

## Estratégia de testes

- Middleware empacotado com esbuild e executado com `fetch` simulado, com user-agents de robôs e de navegador.
- Playwright na SPA com API simulada: título, descrição, canônica e JSON-LD, e restauração ao sair da página.
- Testes do sanitizador com iframes de outros sites, `javascript:` e `onerror`.
- Depois do deploy: Google Search Console e depurador de compartilhamento.

## Ordem de entrega

Só site. O middleware depende de rotas públicas que já existiam na API.
