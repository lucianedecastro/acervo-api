# 002 — Marcos e Protagonistas: plano técnico

## Abordagem

Uma coleção própria para marcos, em que o marco é o protagonista e a atleta é referência obrigatória. A marcação de Protagonista é um booleano na atleta. A renomeação acontece só na camada visível (textos, rotas do site, relatórios, OpenAPI); a API mantém nomes antigos por compatibilidade.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Coleção `marcos_pioneiros` separada | Campo dentro da atleta | Uma atleta pode ter vários marcos, e o marco tem fonte, imagem e itens próprios. |
| `pioneira` como booleano independente da categoria | Derivar da categoria | Destaque é decisão editorial, não atributo da categoria. |
| Na renomeação, manter `/pioneiras` e o campo `pioneira` na API | Renomear rotas e migrar dados | Zero migração e o site antigo continua funcionando durante o deploy. |
| Redirecionamento 301 no `vercel.json` e `<Navigate>` na SPA | Só redirecionar na SPA | Robôs não executam JavaScript; o 301 preserva a indexação. |

## Modelo de dados

- `MarcoPioneiro`: `atletaId`, `ano`, `dataExtenso`, `titulo`, `descricao`, `fonte`, `fonteUrl`, `imagem`, `itensIds`, `status`.
- `Atleta.pioneira` (boolean, exposto em `AtletaPublicoDTO`).

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET /pioneiras?modalidadeId=&atletaId=` | Público | Linha do tempo de marcos |
| `GET /pioneiras/{id}` | Público | Detalhe com itens públicos |
| `/pioneiras/admin/**` e `POST /pioneiras/admin/{id}/imagem` | ADMIN | Cadastro e imagem |
| `GET /atletas?pioneira=true` | Público | Protagonistas |
| `PATCH /atletas/{id}/pioneira?valor=` | ADMIN | Marcar na lista |

## Site

- `/marcos`, `/marcos/:id`, `/protagonistas`, seção na Home, Admin > Marcos, caixa e filtro Protagonista em Admin > Atletas.
- Cabeçalho com nome completo em duas linhas e menu sanduíche.

## Riscos e mitigação

- **Links antigos indexados pelo Google.** Mitigação: 301 e sitemap com `/marcos/:id`.
- **Deploys fora de ordem.** Mitigação: a API não muda de contrato, então pode subir antes ou depois do site.

## Estratégia de testes

- `MarcoPioneiroServiceTest`: só marcos publicados de atletas publicáveis; só itens públicos no detalhe.
- `SecurityRulesTest`: admin vs. público.
- `AtletaCuradoriaServiceTest`: marcação e filtro.
- `RelatorioExportTest`: textos novos nos relatórios.
- Site: prévias do cabeçalho em 1440 px e iPhone 13.

## Ordem de entrega

API (acervo-api#2, #3) antes do site (acervo-front#2, #3). Na renomeação (acervo-api#24, acervo-front#43), qualquer ordem.
