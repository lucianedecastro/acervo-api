# 001 — Pente fino do MVP: tarefas

## Fase 1 — Vazamento de dados

- [x] T01 Perfil público só com itens públicos, em `ItemAcervoResponseDTO` (RF-01, CA-01) — acervo-api#1
- [x] T02 Atleta com verificação rejeitada fora do público (RF-05) — acervo-api#1

## Fase 2 — Telas quebradas

- [x] T03 `PUT /atletas/me` com DTO restrito (RF-03) — acervo-api#1
- [x] T04 Tela "Editar perfil" da atleta carrega dados e usa a rota nova — acervo-front#1
- [x] T05 Limites de tamanho folgados em `PUT /atletas/me` e erro com o nome do campo — acervo-api#8, acervo-front#10
- [x] T06 [P] Tipos de item iguais ao enum da API (RF-08) — acervo-front#1
- [x] T07 [P] Etiqueta da modalidade real na página do item, no lugar de "Futebol feminino" fixo — acervo-front#7
- [x] T08 [P] Foto de perfil no "Meu perfil" da atleta — acervo-front#35

## Fase 3 — Consistência

- [x] T09 Exclusão com itens devolve 409 (RF-04, CA-02) — acervo-api#1
- [x] T10 Slug único no cadastro e estável na edição (RF-06) — acervo-api#1
- [x] T11 Campo nulo mantém o valor no formulário do admin (RF-07, CA-04) — acervo-api#3, acervo-front#3
- [x] T12 Campo opcional de nova senha no formulário da atleta — acervo-front#20
- [x] T13 Filtro JWT executa a cadeia uma vez (CA-03) — acervo-api#6
- [x] T14 Sanitização de HTML com DOMPurify (RF-09) — acervo-front#1

## Fase 4 — Verificação e entrega

- [x] T15 `mvn verify` passando, com `AtletaCuradoriaServiceTest`, `JwtAuthFilterTest` e regras em `SecurityRulesTest`
- [x] T16 Site com `tsc`, lint e build limpos
- [x] T17 Publicar API e depois site
