# 007 — Autorizações de outras pessoas na imagem: plano técnico

## Abordagem

As pessoas retratadas viram uma lista dentro do próprio item, com status e nível por pessoa. O `AutorizacaoImagemService` concentra as regras, e o `LicenciamentoService` só pergunta "este item pode ser licenciado para este uso?".

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| `pessoasNaImagem` embutida no `ItemAcervo` | Coleção separada | A autorização só faz sentido junto do item, e a leitura é sempre por item. |
| `presencaImagem` calculada pela lista na tela (dois checks) | Quatro botões de opção | Mais simples para a atleta; o tipo sai da lista. |
| Níveis cumulativos `PESQUISA` ⊂ `EDITORIAL` ⊂ `COMERCIAL` | Permissões independentes | Reflete como as pessoas pensam o consentimento. |
| Autorização sem nível = todos os usos | Exigir nova conferência | Sem migração e sem invalidar decisões já tomadas. |
| Termo no Cloudinary privado, conferido com a mesma rotina dos contratos | Upload público | Dados pessoais. |

## Modelo de dados

- `ItemAcervo.presencaImagem`: `SO_TITULAR`, `OUTRAS_IDENTIFICADAS`, `NAO_IDENTIFICADAS`, `COLETIVA`.
- `PessoaNaImagem`: nome, `atletaId` opcional, status, termo, conferência, `usosAutorizados`, `aceitaRateio`.

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET`, `PUT /atletas/me/autorizacoes-imagem/itens/{itemId}` | ATLETA (itens dela) | Declarar pessoas |
| `POST .../pessoas/{pessoaId}/termo` | ATLETA ou ADMIN | Enviar termo |
| `GET`, `PUT /acervo/admin/autorizacoes-imagem/itens/{itemId}` | ADMIN | Lista e formulário |
| `POST /acervo/admin/autorizacoes-imagem/itens/{itemId}/pessoas/{pessoaId}/decisao` | ADMIN | Autorizar com nível, recusar, revogar |

## Site

- Seção "Pessoas na imagem" em Admin > Acervo > Revisar e em Meu acervo.
- `/dashboard/autorizacoes` (atleta) e `/admin/autorizacoes-imagem` (curadoria) com filtros, passo a passo em 3 etapas, atalho `?item=` e busca com sugestões.
- Tipo de uso como lista na simulação; comercial bloqueado sem autorizações.
- Modelo do termo em `public/modelos/termo-anuencia-imagem-modelo.pdf`.

## Riscos e mitigação

- **Pressão sobre pessoas retratadas.** Mitigação: textos acolhedores, recusa respeitada e a curadoria pode fazer o contato.

## Estratégia de testes

- `AutorizacaoImagemTest`: ciclo de status, bloqueio comercial, memorial na lista, níveis, autorização legada.
- Suíte: 142 → 174 testes.

## Ordem de entrega

API (acervo-api#12, #17) antes do site (acervo-front#14, #27). Os atalhos (acervo-front#25, #26) são só do site.
