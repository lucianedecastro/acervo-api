# 001 — Pente fino do MVP: plano técnico

## Abordagem

Uma revisão de ponta a ponta (API e site), agrupando as correções por risco: primeiro o que vazava dados, depois o que quebrava telas, por fim consistência. Cada correção vem com teste que falharia antes dela.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| DTO `ItemAcervoResponseDTO` no perfil público | Anotar a entidade com `@JsonIgnore` | A entidade é usada também pela curadoria; um DTO deixa explícito o que é público. |
| Rota nova `PUT /atletas/me` com DTO restrito | Reaproveitar a rota de admin | A rota de admin aceita campos que a atleta não pode mudar. |
| No `JwtAuthFilter`, resolver a autenticação primeiro (`Optional`) e chamar `chain.filter` uma única vez no fim | Manter `switchIfEmpty(chain.filter(...))` | `chain.filter` devolve `Mono<Void>`, sempre vazio, então o `switchIfEmpty` rodava a cadeia de novo depois da resposta enviada. |
| Campo nulo no formulário mantém o valor | Exigir o formulário completo | O formulário do admin não envia dados financeiros nem senha. |
| DOMPurify no site para HTML de biografias | Confiar no editor | O conteúdo é gravado por várias pessoas e exibido a todas. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET /atletas/perfil/{slug}` | Público | Perfil com itens públicos em DTO |
| `GET /acervo/admin`, `GET /acervo/admin/atleta/{atletaId}` | ADMIN | Todos os status |
| `PUT /atletas/me` | ATLETA | Edição restrita do próprio perfil |
| `DELETE /atletas/{id}` | ADMIN | 409 quando há itens |

## Riscos e mitigação

- **O filtro de JWT é usado por todas as rotas.** Mitigação: teste dedicado com token válido, inválido e usuário removido, contando quantas vezes a cadeia roda.
- **Limites de tamanho mais rígidos em `PUT /atletas/me` travavam dados gravados pelo admin.** Mitigação: limites folgados (biografia até 100 mil caracteres).

## Estratégia de testes

- `AtletaCuradoriaServiceTest`: exclusão com itens, slug estável, campos nulos preservados.
- `SecurityRulesTest`: quem acessa cada rota nova.
- `JwtAuthFilterTest`: cadeia executada uma vez (2 de 3 casos falhavam antes da correção).
- Site: `tsc --noEmit`, `vite build` e lint limpos.

## Ordem de entrega

API (acervo-api#1) antes do site (acervo-front#1).
