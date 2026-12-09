# 008 — Meu acervo da atleta: plano técnico

## Abordagem

Rotas próprias da atleta em `/atletas/me/acervo`, separadas das rotas da curadoria, com a API impondo os campos que a atleta não pode decidir. Reaproveita o modelo `ItemAcervo` e o upload existente.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Rotas separadas sob `/atletas/me/acervo` | Reaproveitar `POST /acervo` com checagem de papel | A regra de segurança por URL fica simples e o contrato de cada rota fica claro. |
| A API força status, titular, curador, preço e domínio público | Confiar no site | Nunca confiar no cliente para regra de negócio. |
| `POST /acervo` e `POST /acervo/{id}/fotos` anotados como só ADMIN | Só a regra de URL | Defesa em profundidade. |
| Rótulo "Aguardando análise" para `EM_ANALISE_JURIDICA` | Mostrar o código | Linguagem clara para a atleta. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET /atletas/me/acervo`, `GET .../{id}` | ATLETA | Listar e ver |
| `POST /atletas/me/acervo`, `PUT .../{id}` | ATLETA | Criar e editar rascunho |
| `POST .../{id}/fotos` | ATLETA | Imagens |
| `POST .../{id}/enviar` | ATLETA | Enviar para a curadoria |
| `DELETE .../{id}` | ATLETA | Apagar rascunho |

## Site

- `/dashboard/acervo` (Meu acervo): cadastro, imagens com legenda, desejo de licenciar, situação.
- `/admin/acervo`: lista global, filtros, busca, revisar e publicar.

## Estratégia de testes

- `ItemAcervoAtletaServiceTest` (5 casos): força rascunho e titular, bloqueia item de outra atleta, exige imagem, envio, edição após envio.
- Telas conferidas com Playwright e API simulada.

## Ordem de entrega

API (acervo-api#13) antes do site (acervo-front#15).
